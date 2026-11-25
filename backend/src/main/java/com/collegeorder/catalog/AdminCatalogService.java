package com.collegeorder.catalog;

import com.collegeorder.catalog.dto.AuditRequest;
import com.collegeorder.catalog.dto.RestaurantRequest;
import com.collegeorder.catalog.dto.RestaurantView;
import com.collegeorder.catalog.dto.ShopAdminUpdateRequest;
import com.collegeorder.catalog.dto.ShopQuery;
import com.collegeorder.catalog.dto.ShopView;
import com.collegeorder.common.BizException;
import com.collegeorder.common.PageResult;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 管理员目录管理：餐厅维护、店铺审核与上架。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminCatalogService {

    private final RestaurantRepository restaurantRepository;
    private final ShopRepository shopRepository;

    @Transactional(readOnly = true)
    public List<RestaurantView> listRestaurants() {
        return restaurantRepository.findAllByOrderBySortOrderAscIdAsc().stream()
                .map(RestaurantView::from)
                .toList();
    }

    @Transactional
    public RestaurantView createRestaurant(RestaurantRequest request) {
        Restaurant restaurant = new Restaurant();
        apply(restaurant, request);
        restaurantRepository.save(restaurant);
        return RestaurantView.from(restaurant);
    }

    @Transactional
    public RestaurantView updateRestaurant(Long id, RestaurantRequest request) {
        Restaurant restaurant = restaurantRepository.findById(id)
                .orElseThrow(() -> BizException.notFound("餐厅不存在"));
        apply(restaurant, request);
        restaurantRepository.save(restaurant);
        return RestaurantView.from(restaurant);
    }

    @Transactional
    public void deleteRestaurant(Long id) {
        Restaurant restaurant = restaurantRepository.findById(id)
                .orElseThrow(() -> BizException.notFound("餐厅不存在"));
        long shopCount = shopRepository.findByRestaurantIdOrderByIdAsc(id).size();
        if (shopCount > 0) {
            throw BizException.conflict("该餐厅下仍有 " + shopCount + " 个店铺，无法删除");
        }
        restaurantRepository.delete(restaurant);
    }

    /**
     * 可排序列白名单：前端传列名，后端映射到实体属性。
     * 不做映射的话，sort 参数会直接拼进 SQL（注入风险）。
     */
    private static final Map<String, String> SHOP_SORTABLE_COLUMNS = Map.of(
            "id", "id",
            "name", "name",
            "restaurantId", "restaurantId",
            "auditStatus", "auditStatus",
            "onShelf", "onShelf",
            "createdAt", "createdAt");

    /**
     * 店铺列表：审核状态 / 关键词 / 所属餐厅过滤 + 服务端排序 + 分页。
     */
    @Transactional(readOnly = true)
    public PageResult<ShopView> listShops(ShopQuery query, int page, int size) {
        Map<Long, String> restaurantNames = restaurantRepository.findAll().stream()
                .collect(Collectors.toMap(Restaurant::getId, Restaurant::getName, (a, b) -> a));

        Pageable pageable = PageRequest.of(
                Math.max(page - 1, 0),
                Math.min(Math.max(size, 1), 100),
                buildShopSort(query));

        Page<Shop> shops = shopRepository.findAll(buildShopSpecification(query), pageable);
        return PageResult.of(shops, shop -> ShopView.from(shop, restaurantNames.get(shop.getRestaurantId())));
    }

    /** 关键词 + 审核状态 + 所属餐厅的动态条件。 */
    private Specification<Shop> buildShopSpecification(ShopQuery query) {
        return (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            String keyword = query.keywordOrNull();
            if (keyword != null) {
                String like = "%" + keyword.toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), like),
                        cb.like(cb.lower(cb.coalesce(root.get("description"), "")), like),
                        cb.like(cb.coalesce(root.get("phone"), ""), like)));
            }

            ShopAuditStatus auditStatus = query.auditStatusOrNull();
            if (auditStatus != null) {
                predicates.add(cb.equal(root.get("auditStatus"), auditStatus));
            }
            if (query.restaurantId() != null) {
                predicates.add(cb.equal(root.get("restaurantId"), query.restaurantId()));
            }

            return predicates.isEmpty() ? cb.conjunction() : cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /** 排序：只认白名单列名；未指定时按 ID 倒序（最新申请在前）。 */
    private Sort buildShopSort(ShopQuery query) {
        String requested = query.sort();
        // Map.of 生成的不可变 Map 用 get(null) 会抛 NPE，必须先判空
        String column = requested == null ? null : SHOP_SORTABLE_COLUMNS.get(requested);
        if (column == null) {
            return Sort.by(Sort.Direction.DESC, "id");
        }
        return Sort.by(query.ascending() ? Sort.Direction.ASC : Sort.Direction.DESC, column);
    }

    /**
     * 管理员修改店铺资料，主要是改归属餐厅。
     *
     * <p>归属变更立即生效：学生端按 shop.restaurantId 归到对应餐厅下，
     * 若新餐厅处于停业状态，该档口会随之变为不可下单。
     */
    @Transactional
    public ShopView updateShop(Long shopId, ShopAdminUpdateRequest request) {
        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> BizException.notFound("店铺不存在"));
        Restaurant restaurant = restaurantRepository.findById(request.restaurantId())
                .orElseThrow(() -> BizException.notFound("目标餐厅不存在"));

        Long oldRestaurantId = shop.getRestaurantId();
        shop.setRestaurantId(restaurant.getId());
        if (request.name() != null && !request.name().isBlank()) {
            shop.setName(request.name().trim());
        }
        if (request.description() != null) {
            shop.setDescription(request.description().isBlank() ? null : request.description().trim());
        }
        shopRepository.save(shop);
        log.info("管理员修改店铺 shopId={} 餐厅 {} → {}",
                shopId, oldRestaurantId, restaurant.getId());
        return ShopView.from(shop, restaurant.getName());
    }

    @Transactional
    public ShopView auditShop(Long shopId, AuditRequest request) {
        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> BizException.notFound("店铺不存在"));
        shop.setAuditRemark(request.remark());
        if (Boolean.TRUE.equals(request.approved())) {
            shop.setAuditStatus(ShopAuditStatus.APPROVED);
            shop.setOnShelf(true);
        } else {
            shop.setAuditStatus(ShopAuditStatus.REJECTED);
            shop.setOnShelf(false);
        }
        shopRepository.save(shop);
        log.info("店铺审核完成 shopId={} 结论={}", shopId, shop.getAuditStatus());
        return ShopView.from(shop);
    }

    @Transactional
    public ShopView setShelf(Long shopId, boolean onShelf) {
        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> BizException.notFound("店铺不存在"));
        if (onShelf && shop.getAuditStatus() != ShopAuditStatus.APPROVED) {
            throw BizException.business("店铺尚未审核通过，无法上架");
        }
        shop.setOnShelf(onShelf);
        shopRepository.save(shop);
        return ShopView.from(shop);
    }

    private void apply(Restaurant restaurant, RestaurantRequest request) {
        restaurant.setName(request.name().trim());
        restaurant.setLocation(request.location().trim());
        restaurant.setDescription(request.description());
        restaurant.setImage(request.image());
        restaurant.setSortOrder(request.sortOrder());
        if (request.teacherOnly() != null) {
            restaurant.setTeacherOnly(request.teacherOnly());
        }
        if (request.status() != null && !request.status().isBlank()) {
            try {
                restaurant.setStatus(RestaurantStatus.valueOf(request.status().trim().toUpperCase()));
            } catch (IllegalArgumentException e) {
                throw BizException.badRequest("餐厅状态只能是 OPEN 或 CLOSED");
            }
        }
    }
}
