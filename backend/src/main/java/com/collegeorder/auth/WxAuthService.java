package com.collegeorder.auth;

import com.collegeorder.account.Account;
import com.collegeorder.account.AccountRepository;
import com.collegeorder.account.AccountRole;
import com.collegeorder.account.AccountStatus;
import com.collegeorder.account.TeacherReviewStatus;
import com.collegeorder.auth.dto.WxLoginRequest;
import com.collegeorder.common.BizException;
import com.collegeorder.common.ErrorCode;
import com.collegeorder.config.AppProperties;
import com.collegeorder.settings.AppSettingService;
import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 微信静默登录。
 *
 * <p>流程：小程序 {@code wx.login()} 取 code → 本服务调 {@code jscode2session} 换 openid
 * → 按 openid 找回账号，没有就自动建一个 → 复用 {@link AuthService} 的令牌签发逻辑。
 * 用户全程看不到登录界面。
 *
 * <p>安全约定：
 * <ul>
 *   <li>AppSecret 只存在于服务端环境变量，任何响应都不带；</li>
 *   <li>openid 不写进 username、不返回前端，日志里也做掩码；</li>
 *   <li>未配置凭证时直接报错，绝不造一个假会话骗过前端。</li>
 * </ul>
 *
 * <p>注意：openid 与 AppID 绑定。测试号、试用小程序、正式小程序的 openid 互不相同，
 * 换 AppID 后老用户会被识别为新用户。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WxAuthService {

    private static final String JSCODE2SESSION = "https://api.weixin.qq.com/sns/jscode2session";

    /** 复用连接与线程资源，避免每次登录新建客户端。 */
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    private final AccountRepository accountRepository;
    private final AuthService authService;
    private final AppProperties properties;
    private final AppSettingService appSettingService;
    private final PasswordEncoder passwordEncoder;
    private final ObjectMapper objectMapper;

    /**
     * 启动即暴露配置状态。
     *
     * <p>之前漏配凭证时没有任何日志，要等用户点进小程序、走一次登录才发现，
     * 而线上的表现只是「要求登录」，看不出根因。这里在启动日志里写清楚，
     * {@code journalctl -u collegeorder | grep 微信} 一眼就能确认。
     */
    @PostConstruct
    void logConfiguration() {
        AppProperties.Wx wx = properties.getWx();
        if (wx.isConfigured()) {
            log.info("微信静默登录已启用 appId={}", maskAppId(wx.getAppId()));
        } else {
            log.warn("微信静默登录未启用：WX_APP_ID / WX_APP_SECRET 未注入，小程序端将降级到账号密码登录");
        }
    }

    @Transactional
    public IssuedTokens login(WxLoginRequest request) {
        AppProperties.Wx wx = properties.getWx();
        if (!wx.isConfigured()) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "服务端未配置微信登录，请使用账号密码登录");
        }

        String openid = exchangeOpenid(wx, request.code());
        Account account = accountRepository.findByOpenid(openid)
                .orElseGet(() -> createAccount(openid));

        if (account.getStatus() == AccountStatus.DISABLED) {
            throw BizException.forbidden("账号已被禁用，请联系管理员");
        }

        log.info("微信静默登录成功 accountId={} openid={}", account.getId(), mask(openid));
        return authService.issueTokens(account);
    }

    /**
     * 用 code 换 openid。session_key 用不上（不解密手机号），不落库、不出日志。
     */
    private String exchangeOpenid(AppProperties.Wx wx, String code) {
        URI uri = UriComponentsBuilder.fromUriString(JSCODE2SESSION)
                .queryParam("appid", wx.getAppId())
                .queryParam("secret", wx.getAppSecret())
                .queryParam("js_code", code)
                .queryParam("grant_type", "authorization_code")
                .build()
                .encode()
                .toUri();

        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();

        HttpResponse<String> response;
        try {
            response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BizException(ErrorCode.INTERNAL_ERROR, "微信服务请求被中断，请重试");
        } catch (IOException e) {
            log.warn("调用 jscode2session 失败: {}", e.getMessage());
            throw new BizException(ErrorCode.INTERNAL_ERROR, "微信服务不可达，请稍后重试");
        }

        if (response.statusCode() != 200) {
            log.warn("jscode2session HTTP {}", response.statusCode());
            throw new BizException(ErrorCode.INTERNAL_ERROR, "微信服务异常，请稍后重试");
        }

        JsonNode body;
        try {
            body = objectMapper.readTree(response.body());
        } catch (RuntimeException e) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "微信返回内容无法解析");
        }
        if (body == null) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "微信返回内容为空");
        }

        int errcode = body.path("errcode").asInt(0);
        if (errcode != 0) {
            throw translateError(errcode, body.path("errmsg").asText(""), code);
        }

        String openid = body.path("openid").asText("");
        if (openid.isBlank()) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "微信未返回 openid");
        }
        return openid;
    }

    /**
     * 把微信错误码翻译成面向用户的文案。
     *
     * <p>这里统一先打一条原始错误日志：40029（code 无效）与 40163（code 已被使用）
     * 对用户是同一句「凭证已失效」，但对排查是两个完全不同的方向
     * （前者多为 appid 与 code 不配对，后者是同一个 code 被提交了两次）。
     * 之前这两支没有日志，线上只能看到我们自己的一句话，等于把证据丢了。
     * code 本身不落日志，只记长度，用于判断「前端是否传了空/被截断的 code」。
     */
    private BizException translateError(int errcode, String errmsg, String code) {
        log.warn("jscode2session 失败 errcode={} errmsg={} codeLen={}",
                errcode, errmsg, code == null ? 0 : code.length());
        return switch (errcode) {
            // code 失效 / 已被使用：前端重新 wx.login 即可，属于可重试
            case 40029, 40163 -> BizException.badRequest("微信登录凭证已失效，请重试");
            case 45011 -> BizException.tooManyRequests("微信登录过于频繁，请稍后再试");
            case 40013 -> new BizException(ErrorCode.INTERNAL_ERROR, "微信登录配置错误：AppID 无效");
            case 40125 -> new BizException(ErrorCode.INTERNAL_ERROR, "微信登录配置错误：AppSecret 无效");
            default -> new BizException(ErrorCode.INTERNAL_ERROR, "微信登录失败，请重试");
        };
    }

    private Account createAccount(String openid) {
        // 自动建号等价于注册，同样受管理端的注册开关约束
        if (!appSettingService.isRegistrationEnabled()) {
            throw BizException.forbidden("注册已关闭，请联系管理员开通账号");
        }

        Account account = new Account();
        account.setUsername(generateUsername());
        // 微信账号没有密码：存随机串的摘要，任何密码都匹配不上，只能走微信登录
        account.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
        account.setNickname("微信用户" + account.getUsername().substring(account.getUsername().length() - 4));
        account.setRole(AccountRole.STUDENT);
        account.setStatus(AccountStatus.ACTIVE);
        account.setTeacherStatus(TeacherReviewStatus.NONE);
        account.setOpenid(openid);
        accountRepository.save(account);

        log.info("微信静默登录自动建号 accountId={} openid={}", account.getId(), mask(openid));
        return account;
    }

    /** 用户名不携带 openid，避免把微信标识泄漏给前端。 */
    private String generateUsername() {
        for (int i = 0; i < 5; i++) {
            String candidate = "wx_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
            if (!accountRepository.existsByUsername(candidate)) {
                return candidate;
            }
        }
        throw new BizException(ErrorCode.INTERNAL_ERROR, "账号创建失败，请重试");
    }

    private String mask(String openid) {
        return openid.length() <= 8 ? "***" : openid.substring(0, 6) + "***";
    }

    /** AppID 不是机密，但没必要整条写进日志；留前 6 位足够区分不同环境。 */
    private String maskAppId(String appId) {
        return appId.length() <= 6 ? "***" : appId.substring(0, 6) + "***";
    }
}
