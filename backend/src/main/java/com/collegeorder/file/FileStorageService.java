package com.collegeorder.file;

import com.collegeorder.common.BizException;
import com.collegeorder.config.AppProperties;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * 图片落盘存储。目前是本机磁盘，返回可直接给前端用的相对 URL；
 * 若以后换对象存储，只需替换本类实现，调用方不受影响。
 *
 * <p>准入判断只看<strong>文件内容</strong>（魔数），不看客户端声明的 Content-Type：
 * 后者完全由客户端决定，把 .html 声明成 image/png 就能骗过纯 MIME 校验。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileStorageService {

    private static final DateTimeFormatter SUB_DIR = DateTimeFormatter.ofPattern("yyyy/MM");

    /** WebP 的 RIFF 容器头长度：RIFF + 4 字节长度 + WEBP。 */
    private static final int WEBP_HEADER_LENGTH = 12;

    private final AppProperties appProperties;

    public String store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw BizException.badRequest("请选择要上传的图片");
        }
        long maxBytes = appProperties.getUpload().getMaxBytes();
        if (file.getSize() > maxBytes) {
            throw BizException.badRequest("图片不能超过 " + (maxBytes / 1024 / 1024) + "MB");
        }

        byte[] content;
        try {
            // 先读进内存再落盘：要读文件头判类型，而 transferTo 会消费掉输入流。
            // 上限 5MB，内存开销可接受。
            content = file.getBytes();
        } catch (IOException e) {
            log.warn("读取上传内容失败 size={}", file.getSize(), e);
            throw BizException.business("图片读取失败，请重试");
        }

        String extension = detectExtension(content);
        if (extension == null) {
            log.warn("拒绝非图片上传 declaredType={} size={}",
                    file.getContentType(), file.getSize());
            throw BizException.badRequest("只支持 JPG / PNG / WebP / GIF 图片");
        }

        String subDir = LocalDate.now().format(SUB_DIR);
        String fileName = UUID.randomUUID().toString().replace("-", "") + extension;
        Path baseDir = Paths.get(appProperties.getUpload().getDir()).toAbsolutePath().normalize();
        Path target = baseDir.resolve(subDir).resolve(fileName);

        try {
            Files.createDirectories(target.getParent());
            Files.write(target, content);
        } catch (IOException e) {
            log.error("图片保存失败 path={}", target, e);
            throw BizException.business("图片保存失败，请稍后重试");
        }

        String url = "/uploads/" + subDir + "/" + fileName;
        log.info("图片已保存 url={} size={} declaredType={}", url, content.length, file.getContentType());
        return url;
    }

    /**
     * 按文件头识别真实类型，返回对应扩展名；识别不出返回 null。
     * 扩展名由内容决定，因此落盘文件名不可能带 .html / .svg 之类可被浏览器执行的后缀。
     */
    private String detectExtension(byte[] content) {
        if (content.length >= 3
                && (content[0] & 0xFF) == 0xFF
                && (content[1] & 0xFF) == 0xD8
                && (content[2] & 0xFF) == 0xFF) {
            return ".jpg";
        }
        if (content.length >= 8
                && (content[0] & 0xFF) == 0x89
                && content[1] == 'P' && content[2] == 'N' && content[3] == 'G'
                && (content[4] & 0xFF) == 0x0D && (content[5] & 0xFF) == 0x0A
                && (content[6] & 0xFF) == 0x1A && (content[7] & 0xFF) == 0x0A) {
            return ".png";
        }
        if (content.length >= 6
                && content[0] == 'G' && content[1] == 'I' && content[2] == 'F'
                && content[3] == '8'
                && (content[4] == '7' || content[4] == '9')
                && content[5] == 'a') {
            return ".gif";
        }
        if (content.length >= WEBP_HEADER_LENGTH
                && content[0] == 'R' && content[1] == 'I' && content[2] == 'F' && content[3] == 'F'
                && content[8] == 'W' && content[9] == 'E' && content[10] == 'B' && content[11] == 'P') {
            return ".webp";
        }
        return null;
    }
}
