package com.collegeorder.catalog;

import com.collegeorder.account.AccountRole;
import com.collegeorder.catalog.dto.DishView;
import com.collegeorder.catalog.dto.MenuView;
import com.collegeorder.catalog.dto.RestaurantView;
import com.collegeorder.catalog.dto.ShopView;
import com.collegeorder.common.BizException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 学生端只读目录。只暴露「审核通过 + 已上架」的店铺。
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CatalogService {

    private final RestaurantRepository restaurantRepository;
    private final ShopRepository shopRepository;
    private final DishRepository dishRepository;
    private final DishCategoryRepository dishCategoryRepository;

    /**
     * 学生端可见的餐厅：营业中，且至少有一个「审核通过 + 已上架」的档口。
     * 教师专用餐厅（teacher_only=1）仅教师可见；role 为 null（匿名）或非教师时过滤掉。
     *
     * <p>否则左列会出现点进去空无一物的餐厅（新建但没档口、或整体停业的食堂）。
     */
    public List<RestaurantView> listRestaurants(AccountRole role) {
        boolean teacher = role == AccountRole.TEACHER;
        Set<Long> restaurantIdsWithShops = shopRepository
                .findByAuditStatusAndOnShelfTrueOrderByIdAsc(ShopAuditStatus.APPROVED).stream()
                .map(Shop::getRestaurantId)
                .collect(Collectors.toSet());
        return restaurantRepository.findAllByOrderBySortOrderAscIdAsc().stream()
                .filter(restaurant -> restaurant.getStatus() == RestaurantStatus.OPEN)
                .filter(restaurant -> teacher || !restaurant.isTeacherOnly())
                .filter(restaurant -> restaurantIdsWithShops.contains(restaurant.getId()))
                .map(RestaurantView::from)
                .toList();
    }

    public List<ShopView> listShops(Long restaurantId, AccountRole role) {
        boolean teacher = role == AccountRole.TEACHER;
        Map<Long, Restaurant> restaurants = restaurantMap();
        // 防绕过：教师专用餐厅下的档口也不给非教师列出来
        Set<Long> teacherOnlyIds = restaurants.values().stream()
                .filter(Restaurant::isTeacherOnly)
                .map(Restaurant::getId)
                .collect(Collectors.toSet());
        List<Shop> shops = restaurantId == null
                ? shopRepository.findByAuditStatusAndOnShelfTrueOrderByIdAsc(ShopAuditStatus.APPROVED)
                : shopRepository.findByRestaurantIdAndAuditStatusAndOnShelfTrueOrderByIdAsc(
                        restaurantId, ShopAuditStatus.APPROVED);
        return shops.stream()
                .filter(shop -> teacher || !teacherOnlyIds.contains(shop.getRestaurantId()))
                .map(shop -> {
                    Restaurant restaurant = restaurants.get(shop.getRestaurantId());
                    return ShopView.from(shop,
                            restaurant == null ? null : restaurant.getName(),
                            isOpen(restaurant));
                })
                .toList();
    }

    public MenuView getMenu(Long shopId, AccountRole role) {
        Shop shop = shopRepository.findById(shopId)
                .filter(s -> s.getAuditStatus() == ShopAuditStatus.APPROVED && s.isOnShelf())
                .orElseThrow(() -> BizException.notFound("店铺不存在或未上架"));

        Restaurant restaurant = restaurantRepository.findById(shop.getRestaurantId()).orElse(null);
        String restaurantName = restaurant == null ? null : restaurant.getName();
        if (restaurant != null && restaurant.isTeacherOnly() && role != AccountRole.TEACHER) {
            throw BizException.notFound("店铺不存在或未上架");
        }

        List<MenuView.CategoryView> categories = dishCategoryRepository
                .findByShopIdOrderBySortOrderAscIdAsc(shopId).stream()
                .map(c -> new MenuView.CategoryView(c.getId(), c.getName(), c.getSortOrder()))
                .toList();

        List<DishView> dishes = dishRepository.findByShopIdOrderByIdAsc(shopId).stream()
                .filter(dish -> dish.getStatus() == DishStatus.ON_SALE)
                .map(DishView::from)
                .toList();

        return new MenuView(ShopView.from(shop, restaurantName, isOpen(restaurant)), categories, dishes);
    }

    private Map<Long, Restaurant> restaurantMap() {
        return restaurantRepository.findAll().stream()
                .collect(Collectors.toMap(Restaurant::getId, Function.identity(), (a, b) -> a));
    }

    /** 餐厅查不到时按营业处理，避免历史脏数据把整家店锁死。 */
    private boolean isOpen(Restaurant restaurant) {
        return restaurant == null || restaurant.getStatus() == RestaurantStatus.OPEN;
    }

    /**
     * 供订单服务复用：取一个可下单的店铺（档口自身可接单 + 所属餐厅营业中）。
     */
    public Shop requireOrderableShop(Long shopId) {
        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> BizException.notFound("店铺不存在"));
        if (!shop.isOrderable()) {
            throw BizException.business("店铺当前不可接单");
        }
        Restaurant restaurant = restaurantRepository.findById(shop.getRestaurantId()).orElse(null);
        if (!isOpen(restaurant)) {
            throw BizException.business("所属餐厅已停业，暂不可下单");
        }
        return shop;
    }

    public Function<Long, String> shopNameResolver() {
        Map<Long, String> names = shopRepository.findAll().stream()
                .collect(Collectors.toMap(Shop::getId, Shop::getName, (a, b) -> a));
        return id -> names.getOrDefault(id, "未知店铺");
    }
}
