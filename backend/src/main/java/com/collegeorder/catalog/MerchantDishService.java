package com.collegeorder.catalog;

import com.collegeorder.catalog.dto.CategoryRequest;
import com.collegeorder.catalog.dto.DishRequest;
import com.collegeorder.catalog.dto.DishView;
import com.collegeorder.common.BizException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 商家餐品管理。所有操作都被强制限定在自己的店铺范围内。
 */
@Service
@RequiredArgsConstructor
public class MerchantDishService {

    private final ShopAccessService shopAccessService;
    private final DishRepository dishRepository;
    private final DishCategoryRepository categoryRepository;

    @Transactional(readOnly = true)
    public List<DishView> listDishes(Long merchantId) {
        Shop shop = shopAccessService.requireShopOf(merchantId);
        return dishRepository.findByShopIdOrderByIdAsc(shop.getId()).stream()
                .map(DishView::from)
                .toList();
    }

    @Transactional
    public DishView createDish(Long merchantId, DishRequest request) {
        Shop shop = shopAccessService.requireShopOf(merchantId);
        requireCategoryBelongsToShop(request.categoryId(), shop.getId());

        Dish dish = new Dish();
        dish.setShopId(shop.getId());
        apply(dish, request);
        dishRepository.save(dish);
        return DishView.from(dish);
    }

    @Transactional
    public DishView updateDish(Long merchantId, Long dishId, DishRequest request) {
        Dish dish = requireOwnedDish(merchantId, dishId);
        requireCategoryBelongsToShop(request.categoryId(), dish.getShopId());
        apply(dish, request);
        dishRepository.save(dish);
        return DishView.from(dish);
    }

    /**
     * 单独调整库存，供商家快速补货 / 沽清。
     */
    @Transactional
    public DishView updateStock(Long merchantId, Long dishId, int stock) {
        if (stock < 0) {
            throw BizException.badRequest("库存不能为负数");
        }
        Dish dish = requireOwnedDish(merchantId, dishId);
        dish.setStock(stock);
        dishRepository.save(dish);
        return DishView.from(dish);
    }

    @Transactional
    public DishView updateStatus(Long merchantId, Long dishId, String status) {
        Dish dish = requireOwnedDish(merchantId, dishId);
        DishStatus target;
        try {
            target = DishStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException | NullPointerException e) {
            throw BizException.badRequest("餐品状态只能是 ON_SALE 或 OFF_SALE");
        }
        dish.setStatus(target);
        dishRepository.save(dish);
        return DishView.from(dish);
    }

    @Transactional
    public void deleteDish(Long merchantId, Long dishId) {
        Dish dish = requireOwnedDish(merchantId, dishId);
        dishRepository.delete(dish);
    }

    @Transactional(readOnly = true)
    public List<DishCategory> listCategories(Long merchantId) {
        Shop shop = shopAccessService.requireShopOf(merchantId);
        return categoryRepository.findByShopIdOrderBySortOrderAscIdAsc(shop.getId());
    }

    @Transactional
    public DishCategory createCategory(Long merchantId, CategoryRequest request) {
        Shop shop = shopAccessService.requireShopOf(merchantId);
        DishCategory category = new DishCategory();
        category.setShopId(shop.getId());
        category.setName(request.name().trim());
        category.setSortOrder(request.sortOrder());
        return categoryRepository.save(category);
    }

    @Transactional
    public void deleteCategory(Long merchantId, Long categoryId) {
        Shop shop = shopAccessService.requireShopOf(merchantId);
        DishCategory category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> BizException.notFound("分类不存在"));
        if (!category.getShopId().equals(shop.getId())) {
            throw BizException.forbidden("无权操作该分类");
        }
        categoryRepository.delete(category);
    }

    private Dish requireOwnedDish(Long merchantId, Long dishId) {
        Shop shop = shopAccessService.requireShopOf(merchantId);
        return dishRepository.findByIdAndShopId(dishId, shop.getId())
                .orElseThrow(() -> BizException.notFound("餐品不存在"));
    }

    private void requireCategoryBelongsToShop(Long categoryId, Long shopId) {
        if (categoryId == null) {
            return;
        }
        DishCategory category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> BizException.notFound("分类不存在"));
        if (!category.getShopId().equals(shopId)) {
            throw BizException.badRequest("分类不属于当前店铺");
        }
    }

    private void apply(Dish dish, DishRequest request) {
        dish.setName(request.name().trim());
        dish.setDescription(request.description());
        dish.setImage(request.image());
        dish.setPrice(request.price());
        dish.setStock(request.stock());
        dish.setCategoryId(request.categoryId());
        if (request.status() != null && !request.status().isBlank()) {
            try {
                dish.setStatus(DishStatus.valueOf(request.status().trim().toUpperCase()));
            } catch (IllegalArgumentException e) {
                throw BizException.badRequest("餐品状态只能是 ON_SALE 或 OFF_SALE");
            }
        }
    }
}
