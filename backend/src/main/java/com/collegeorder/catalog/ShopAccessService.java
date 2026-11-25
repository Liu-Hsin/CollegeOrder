package com.collegeorder.catalog;

import com.collegeorder.common.BizException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 商家与店铺的归属校验。所有商家接口都必须先过这一关，杜绝越权操作他人店铺。
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ShopAccessService {

    private final ShopRepository shopRepository;

    public Shop requireShopOf(Long merchantId) {
        return shopRepository.findByMerchantId(merchantId)
                .orElseThrow(() -> BizException.forbidden("当前账号尚未关联店铺"));
    }

    public Shop requireOwnedShop(Long merchantId, Long shopId) {
        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> BizException.notFound("店铺不存在"));
        if (!shop.getMerchantId().equals(merchantId)) {
            throw BizException.forbidden("无权操作该店铺");
        }
        return shop;
    }
}
