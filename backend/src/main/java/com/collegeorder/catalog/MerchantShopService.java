package com.collegeorder.catalog;

import com.collegeorder.catalog.dto.ShopCreateRequest;
import com.collegeorder.catalog.dto.ShopUpdateRequest;
import com.collegeorder.catalog.dto.ShopView;
import com.collegeorder.common.BizException;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 商家店铺管理：开店申请、资料维护、营业状态切换。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MerchantShopService {

    private final ShopRepository shopRepository;
    private final RestaurantRepository restaurantRepository;
    private final ShopAccessService shopAccessService;

    @Transactional(readOnly = true)
    public Optional<ShopView> findMyShop(Long merchantId) {
        return shopRepository.findByMerchantId(merchantId).map(this::toView);
    }

    @Transactional
    public ShopView createShop(Long merchantId, ShopCreateRequest request) {
        if (shopRepository.existsByMerchantId(merchantId)) {
            throw BizException.conflict("当前账号已创建过店铺");
        }
        Restaurant restaurant = restaurantRepository.findById(request.restaurantId())
                .orElseThrow(() -> BizException.notFound("餐厅不存在"));

        Shop shop = new Shop();
        shop.setMerchantId(merchantId);
        shop.setRestaurantId(restaurant.getId());
        shop.setName(request.name().trim());
        shop.setDescription(request.description());
        shop.setLogo(request.logo());
        shop.setPhone(blankToNull(request.phone()));
        shop.setBusinessHours(request.businessHours());
        shop.setAutoSchedule(request.autoSchedule() == null || request.autoSchedule());
        shop.setStatus(ShopStatus.CLOSED);
        shop.setAuditStatus(ShopAuditStatus.PENDING);
        shop.setOnShelf(false);
        shopRepository.save(shop);

        log.info("商家提交开店申请 merchantId={} shopId={} restaurantId={}",
                merchantId, shop.getId(), restaurant.getId());
        return toView(shop);
    }

    @Transactional
    public ShopView updateShop(Long merchantId, ShopUpdateRequest request) {
        Shop shop = shopAccessService.requireShopOf(merchantId);
        shop.setName(request.name().trim());
        shop.setDescription(request.description());
        shop.setLogo(request.logo());
        shop.setPhone(blankToNull(request.phone()));
        shop.setBusinessHours(request.businessHours());
        if (request.autoSchedule() != null) {
            shop.setAutoSchedule(request.autoSchedule());
        }
        if (!request.isValidAcceptTimeout()) {
            throw BizException.badRequest("自动取消时长至少 5 分钟，或填 0 表示不自动取消");
        }
        if (request.autoAccept() != null) {
            shop.setAutoAccept(request.autoAccept());
        }
        if (request.acceptTimeoutMinutes() != null) {
            shop.setAcceptTimeoutMinutes(request.acceptTimeoutMinutes());
        }
        shopRepository.save(shop);
        return toView(shop);
    }

    @Transactional
    public ShopView changeStatus(Long merchantId, String status) {
        Shop shop = shopAccessService.requireShopOf(merchantId);
        if (shop.getAuditStatus() != ShopAuditStatus.APPROVED) {
            throw BizException.business("店铺尚未通过审核，无法营业");
        }
        if (shop.isAutoSchedule()) {
            throw BizException.business("已开启按营业时间自动开关店，如需手动切换请先在店铺设置里关闭自动开关");
        }
        ShopStatus target;
        try {
            target = ShopStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException | NullPointerException e) {
            throw BizException.badRequest("营业状态只能是 OPEN 或 CLOSED");
        }
        shop.setStatus(target);
        shopRepository.save(shop);
        return toView(shop);
    }

    private ShopView toView(Shop shop) {
        String restaurantName = restaurantRepository.findById(shop.getRestaurantId())
                .map(Restaurant::getName)
                .orElse(null);
        return ShopView.from(shop, restaurantName);
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
