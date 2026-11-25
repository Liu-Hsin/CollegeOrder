package com.collegeorder.seed;

import com.collegeorder.account.Account;
import com.collegeorder.account.AccountRepository;
import com.collegeorder.account.AccountRole;
import com.collegeorder.account.AccountStatus;
import com.collegeorder.account.TeacherReviewStatus;
import com.collegeorder.account.UserAddress;
import com.collegeorder.account.UserAddressRepository;
import com.collegeorder.catalog.Dish;
import com.collegeorder.catalog.DishCategory;
import com.collegeorder.catalog.DishCategoryRepository;
import com.collegeorder.catalog.DishRepository;
import com.collegeorder.catalog.DishStatus;
import com.collegeorder.catalog.Restaurant;
import com.collegeorder.catalog.RestaurantRepository;
import com.collegeorder.catalog.RestaurantStatus;
import com.collegeorder.catalog.Shop;
import com.collegeorder.catalog.ShopAuditStatus;
import com.collegeorder.catalog.ShopRepository;
import com.collegeorder.catalog.ShopStatus;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 演示数据播种。仅在 app.seed.enabled=true 时执行，且只在库为空时插入，可反复启动。
 * 生产环境务必保持关闭。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.seed", name = "enabled", havingValue = "true")
public class DemoDataSeeder implements ApplicationRunner {

    private final AccountRepository accountRepository;
    private final UserAddressRepository addressRepository;
    private final RestaurantRepository restaurantRepository;
    private final ShopRepository shopRepository;
    private final DishCategoryRepository categoryRepository;
    private final DishRepository dishRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (accountRepository.existsByUsername("admin")) {
            log.info("演示数据已存在，跳过播种");
            return;
        }
        log.info("开始播种演示数据……");

        Account admin = account("admin", "admin123", "系统管理员", AccountRole.ADMIN, null);
        Account merchant1 = account("merchant1", "merchant123", "川味小厨·张老板", AccountRole.MERCHANT, "13800000001");
        Account merchant2 = account("merchant2", "merchant123", "面食工坊·李老板", AccountRole.MERCHANT, "13800000002");
        Account merchant3 = account("merchant3", "merchant123", "清真牛肉面·马老板", AccountRole.MERCHANT, "13800000005");
        Account student = account("student1", "student123", "小明", AccountRole.STUDENT, "13800000003");
        account("teacher1", "teacher123", "王老师", AccountRole.TEACHER, "13800000004");

        UserAddress address = new UserAddress();
        address.setAccountId(student.getId());
        address.setContactName("小明");
        address.setContactPhone("13800000003");
        address.setArea("东校区");
        address.setBuilding("紫荆公寓 6 号楼");
        address.setRoom("412");
        address.setDefaultAddress(true);
        addressRepository.save(address);

        Restaurant canteen1 = restaurant("第一食堂", "东校区生活区 1 号楼", "学生最常去的大众食堂", 1);
        Restaurant canteen2 = restaurant("第二食堂", "西校区生活区 3 号楼", "以面食和清真档口见长", 2);
        Restaurant staff = restaurant("教工餐厅", "行政楼一层", "面向教职工的安静就餐区", 3);
        staff.setTeacherOnly(true);
        restaurantRepository.save(staff);

        Shop shop1 = shop(canteen1, merchant1, "川味小厨", "地道川菜，微辣可调", "07:00-21:00", true);
        Shop shop2 = shop(canteen2, merchant2, "面食工坊", "手工拉面与水饺", "06:30-20:30", true);
        shop(canteen2, merchant3, "清真牛肉面", "兰州风味，清汤牛肉", "07:00-19:00", false);

        DishCategory staple = category(shop1, "主食", 1);
        DishCategory drinks = category(shop1, "饮品", 2);

        dish(shop1, staple, "宫保鸡丁盖饭", "鸡腿肉配花生米，微辣", new BigDecimal("15.00"), 50);
        dish(shop1, staple, "鱼香肉丝盖饭", "经典川味，酸甜微辣", new BigDecimal("14.00"), 40);
        dish(shop1, staple, "麻婆豆腐盖饭", "嫩豆腐配牛肉末", new BigDecimal("13.00"), 30);
        dish(shop1, drinks, "冰镇酸梅汤", "自制酸梅汤，500ml", new BigDecimal("4.00"), 100);
        dish(shop1, drinks, "鲜榨橙汁", "每日现榨", new BigDecimal("6.50"), 20);

        DishCategory noodle = category(shop2, "面食", 1);
        dish(shop2, noodle, "红烧牛肉面", "牛腩慢炖三小时", new BigDecimal("16.00"), 35);
        dish(shop2, noodle, "手工猪肉水饺", "12 只装，皮薄馅大", new BigDecimal("12.00"), 25);

        log.info("演示数据播种完成：账号 admin/admin123、merchant1/merchant123、student1/student123、teacher1/teacher123");
    }

    private Account account(String username, String rawPassword, String nickname,
                            AccountRole role, String phone) {
        Account account = new Account();
        account.setUsername(username);
        account.setPasswordHash(passwordEncoder.encode(rawPassword));
        account.setNickname(nickname);
        account.setPhone(phone);
        account.setRole(role);
        account.setStatus(AccountStatus.ACTIVE);
        // 教师账号视为已通过认证，否则认证状态显示会与角色矛盾
        if (role == AccountRole.TEACHER) {
            account.setTeacherStatus(TeacherReviewStatus.APPROVED);
            account.setRealName(nickname);
            account.setStaffNo("T" + String.format("%05d", Math.abs(nickname.hashCode() % 100000)));
            account.setDepartment("演示学院");
        }
        return accountRepository.save(account);
    }

    private Restaurant restaurant(String name, String location, String description, int sort) {
        Restaurant restaurant = new Restaurant();
        restaurant.setName(name);
        restaurant.setLocation(location);
        restaurant.setDescription(description);
        restaurant.setStatus(RestaurantStatus.OPEN);
        restaurant.setSortOrder(sort);
        return restaurantRepository.save(restaurant);
    }

    private Shop shop(Restaurant restaurant, Account merchant, String name, String description,
                      String hours, boolean approved) {
        Shop shop = new Shop();
        shop.setRestaurantId(restaurant.getId());
        shop.setMerchantId(merchant.getId());
        shop.setName(name);
        shop.setDescription(description);
        shop.setBusinessHours(hours);
        shop.setStatus(approved ? ShopStatus.OPEN : ShopStatus.CLOSED);
        shop.setAuditStatus(approved ? ShopAuditStatus.APPROVED : ShopAuditStatus.PENDING);
        shop.setOnShelf(approved);
        return shopRepository.save(shop);
    }

    private DishCategory category(Shop shop, String name, int sort) {
        DishCategory category = new DishCategory();
        category.setShopId(shop.getId());
        category.setName(name);
        category.setSortOrder(sort);
        return categoryRepository.save(category);
    }

    private void dish(Shop shop, DishCategory category, String name, String description,
                      BigDecimal price, int stock) {
        Dish dish = new Dish();
        dish.setShopId(shop.getId());
        dish.setCategoryId(category.getId());
        dish.setName(name);
        dish.setDescription(description);
        dish.setPrice(price);
        dish.setStock(stock);
        dish.setStatus(DishStatus.ON_SALE);
        dishRepository.save(dish);
    }
}
