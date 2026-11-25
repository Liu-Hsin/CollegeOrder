import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 临时：往开发库插入一批演示数据（餐厅 / 店铺 / 餐品 / 各状态订单）。
 *
 * 用法（在 backend 目录下执行，因为要读 .env）：
 *   set -a && . ./.env && set +a
 *   java -cp "$HOME/.m2/repository/com/mysql/mysql-connector-j/26.10.0/mysql-connector-j-26.10.0.jar" tools/SeedExtra.java
 *
 * 已存在 merchant4 时直接退出，不会重复插入。
 * 插入完成后会把本次生成的 id 清单写入 tools/seed-ids.txt，
 * 清理时用 CleanSeed（只删清单里的行，不按 id 范围猜）。
 */
public class SeedExtra {

    static final Random RND = new Random(20261124L);
    static final DateTimeFormatter NO_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    static Connection c;
    static LocalDateTime NOW = LocalDateTime.now();

    // 账号
    static long student1Id, student2Id, student3Id, teacherId;
    static String studentHash;

    // 店铺 -> 菜品
    static final Map<Long, List<DishRow>> DISHES = new LinkedHashMap<>();
    static final List<Long> NEW_SHOP_IDS = new ArrayList<>();
    static final List<Long> NEW_ACCOUNT_IDS = new ArrayList<>();
    static final List<Long> NEW_RESTAURANT_IDS = new ArrayList<>();
    static final List<Long> NEW_ORDER_IDS = new ArrayList<>();
    static final Set<String> USED_ORDER_NO = new HashSet<>();

    record DishRow(long id, String name, BigDecimal price) {}

    record Line(DishRow dish, int qty) {}

    public static void main(String[] args) throws Exception {
        String url = "jdbc:mysql://" + System.getenv("DB_HOST") + ":" + System.getenv("DB_PORT")
                + "/" + System.getenv("DB_NAME")
                + "?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf8&allowPublicKeyRetrieval=true";
        c = DriverManager.getConnection(url, System.getenv("DB_USERNAME"), System.getenv("DB_PASSWORD"));
        c.setAutoCommit(false);
        try {
            if (exists("SELECT 1 FROM account WHERE username='merchant4'")) {
                System.out.println("[SKIP] merchant4 already exists - demo data was inserted before.");
                return;
            }
            loadBaseAccounts();
            insertAccounts();
            Map<String, Long> restaurants = insertRestaurants();
            insertShops(restaurants);
            insertCategoriesAndDishes();
            int orders = insertOrders();
            refreshSalesCount();
            c.commit();
            writeIdFile();
            System.out.println("[OK] inserted: accounts=14 restaurants=5 shops=" + NEW_SHOP_IDS.size()
                    + " dishes=" + DISHES.values().stream().mapToInt(List::size).sum()
                    + " orders=" + orders);
        } catch (Exception e) {
            c.rollback();
            throw e;
        } finally {
            c.close();
        }
    }

    // ---------------------------------------------------------------- accounts

    static void loadBaseAccounts() throws SQLException {
        try (Statement s = c.createStatement();
             ResultSet r = s.executeQuery(
                     "SELECT id, username, password_hash FROM account WHERE username IN ('student1','teacher1')")) {
            while (r.next()) {
                if ("student1".equals(r.getString(2))) {
                    student1Id = r.getLong(1);
                    studentHash = r.getString(3);
                } else {
                    teacherId = r.getLong(1);
                }
            }
        }
    }

    static void insertAccounts() throws SQLException {
        // 复用 student1 的 BCrypt 摘要：明文同为 student123，BCrypt 每次校验都会重新比对
        student2Id = account("student2", studentHash, "李雷", "STUDENT", "13800000011");
        student3Id = account("student3", studentHash, "韩梅梅", "STUDENT", "13800000012");

        String[][] merchants = {
                {"merchant4", "兰州拉面馆·马师傅", "13800000021"},
                {"merchant5", "新疆大盘鸡·艾力", "13800000022"},
                {"merchant6", "清真快餐·海姐", "13800000023"},
                {"merchant7", "快炒窗口·刘师傅", "13800000024"},
                {"merchant8", "砂锅拌饭·陈姐", "13800000025"},
                {"merchant9", "轻食沙拉·周小姐", "13800000026"},
                {"merchant10", "豆浆油条铺·王婶", "13800000027"},
                {"merchant11", "包子粥铺·赵师傅", "13800000028"},
                {"merchant12", "小炒精品·孙师傅", "13800000029"},
                {"merchant13", "养生汤馆·吴阿姨", "13800000030"},
                {"merchant14", "长沙米粉·谭老板", "13800000031"},
                {"merchant15", "螺蛳粉·韦老板", "13800000032"},
        };
        for (String[] m : merchants) {
            account(m[0], studentHash, m[1], "MERCHANT", m[2]);
        }
    }

    static long account(String username, String hash, String nickname, String role, String phone)
            throws SQLException {
        String sql = "INSERT INTO account (username, password_hash, nickname, phone, role, status, created_at, updated_at)"
                + " VALUES (?,?,?,?,?,'ACTIVE',?,?)";
        try (PreparedStatement p = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            p.setString(1, username);
            p.setString(2, hash);
            p.setString(3, nickname);
            p.setString(4, phone);
            p.setString(5, role);
            p.setTimestamp(6, Timestamp.valueOf(NOW.minusDays(40)));
            p.setTimestamp(7, Timestamp.valueOf(NOW.minusDays(40)));
            p.executeUpdate();
            long id = key(p);
            NEW_ACCOUNT_IDS.add(id);
            return id;
        }
    }

    // ------------------------------------------------------------- restaurants

    static Map<String, Long> insertRestaurants() throws SQLException {
        String[][] rows = {
                {"民族餐厅", "西校区生活区 5 号楼", "清真与西北风味，牛羊肉为主", "OPEN", "5"},
                {"南苑餐厅", "南校区生活区 2 号楼", "紧邻教学楼，主打快节奏简餐", "OPEN", "6"},
                {"北苑餐厅", "北校区生活区 1 号楼", "早餐种类最多，六点半就开门", "OPEN", "7"},
                {"教工二餐厅", "行政楼二层", "小炒与汤品，适合多人聚餐", "OPEN", "8"},
                {"东苑风味餐厅", "东校区生活区 4 号楼", "地方小吃集合，正在整修", "CLOSED", "9"},
        };
        Map<String, Long> ids = new LinkedHashMap<>();
        String sql = "INSERT INTO restaurant (name, location, description, status, sort_order, created_at, updated_at)"
                + " VALUES (?,?,?,?,?,?,?)";
        for (String[] r : rows) {
            try (PreparedStatement p = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                p.setString(1, r[0]);
                p.setString(2, r[1]);
                p.setString(3, r[2]);
                p.setString(4, r[3]);
                p.setInt(5, Integer.parseInt(r[4]));
                p.setTimestamp(6, Timestamp.valueOf(NOW.minusDays(30)));
                p.setTimestamp(7, Timestamp.valueOf(NOW.minusDays(30)));
                p.executeUpdate();
                long rid = key(p);
                NEW_RESTAURANT_IDS.add(rid);
                ids.put(r[0], rid);
            }
        }
        return ids;
    }

    // ------------------------------------------------------------------- shops

    static void insertShops(Map<String, Long> restaurants) throws SQLException {
        Object[][] rows = {
                {"民族餐厅", "merchant4", "兰州拉面馆", "一清二白三红四绿，现拉现煮", "06:30-21:00", "OPEN", true},
                {"民族餐厅", "merchant5", "新疆大盘鸡", "大盘鸡配手工皮带面", "10:30-20:30", "OPEN", true},
                {"民族餐厅", "merchant6", "清真快餐", "手抓饭、羊肉串、馕包肉", "10:00-20:00", "OPEN", true},
                {"南苑餐厅", "merchant7", "快炒窗口", "下单三分钟出锅，赶课首选", "10:30-14:00", "OPEN", true},
                {"南苑餐厅", "merchant8", "砂锅拌饭", "石锅现做，锅巴香脆", "10:30-21:00", "OPEN", true},
                {"南苑餐厅", "merchant9", "轻食沙拉", "低卡轻食，热量标注", "09:00-20:00", "CLOSED", true},
                {"北苑餐厅", "merchant10", "豆浆油条铺", "现磨豆浆，油条现炸", "06:00-10:00", "OPEN", true},
                {"北苑餐厅", "merchant11", "包子粥铺", "八种包子，六种粥", "06:00-11:00", "OPEN", true},
                {"教工二餐厅", "merchant12", "小炒精品", "现点现炒，可少油少辣", "11:00-20:30", "OPEN", true},
                {"教工二餐厅", "merchant13", "养生汤馆", "每日两款老火靓汤", "11:00-19:30", "OPEN", true},
                {"东苑风味餐厅", "merchant14", "长沙米粉", "正宗圆粉，码子现炒", "07:00-21:00", "CLOSED", false},
                {"东苑风味餐厅", "merchant15", "螺蛳粉专门店", "正宗柳州风味", "10:00-21:30", "CLOSED", false},
        };
        String sql = "INSERT INTO shop (restaurant_id, merchant_id, name, description, logo, phone, business_hours,"
                + " auto_schedule, status, audit_status, audit_remark, on_shelf, created_at, updated_at)"
                + " VALUES (?,?,?,?,NULL,?,?,1,?,?,?,?,?,?)";
        for (Object[] r : rows) {
            long merchantId = idOfAccount((String) r[1]);
            boolean shelf = (boolean) r[6];
            try (PreparedStatement p = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                p.setLong(1, restaurants.get((String) r[0]));
                p.setLong(2, merchantId);
                p.setString(3, (String) r[2]);
                p.setString(4, (String) r[3]);
                p.setString(5, String.format("138%08d", 2000 + NEW_SHOP_IDS.size()));
                p.setString(6, (String) r[4]);
                p.setString(7, (String) r[5]);
                p.setString(8, shelf ? "APPROVED" : "PENDING");
                p.setString(9, shelf ? null : "资料审核中，补充健康证后通过");
                p.setInt(10, shelf ? 1 : 0);
                p.setTimestamp(11, Timestamp.valueOf(NOW.minusDays(25)));
                p.setTimestamp(12, Timestamp.valueOf(NOW.minusDays(25)));
                p.executeUpdate();
                NEW_SHOP_IDS.add(key(p));  // 同时用于 CleanSeed 的精确删除
            }
        }
    }

    // -------------------------------------------------------------- categories

    static void insertCategoriesAndDishes() throws SQLException {
        Object[][] menu = {
                // shop 名, 分类, 菜名, 描述, 价格, 库存
                {"兰州拉面馆", "面食", "牛肉拉面", "一清二白，现拉现煮", "15.00", 60},
                {"兰州拉面馆", "面食", "加肉牛肉面", "双份牛肉", "22.00", 40},
                {"兰州拉面馆", "小菜", "凉拌牛腱", "麻辣爽口", "18.00", 25},
                {"兰州拉面馆", "小菜", "凉拌黄瓜", "蒜香清爽", "6.00", 50},

                {"新疆大盘鸡", "主菜", "大盘鸡（中份）", "两人份，配皮带面", "38.00", 30},
                {"新疆大盘鸡", "主食", "皮带面", "手工宽面", "6.00", 80},
                {"新疆大盘鸡", "烧烤", "羊肉串（5 串）", "孜然味", "15.00", 60},
                {"新疆大盘鸡", "饮品", "手工酸奶", "微酸解腻", "6.00", 40},

                {"清真快餐", "主食", "手抓饭", "羊肉胡萝卜焖饭", "18.00", 35},
                {"清真快餐", "主食", "馕包肉", "馕吸满肉汁", "25.00", 20},
                {"清真快餐", "小菜", "椒麻鸡", "半只，麻香", "28.00", 15},

                {"快炒窗口", "盖饭", "青椒肉丝盖饭", "现炒，米饭免费加", "13.00", 50},
                {"快炒窗口", "盖饭", "番茄炒蛋盖饭", "酸甜下饭", "12.00", 50},
                {"快炒窗口", "盖饭", "干煸四季豆盖饭", "微辣", "14.00", 40},

                {"砂锅拌饭", "拌饭", "石锅拌饭", "配韩式辣酱", "16.00", 40},
                {"砂锅拌饭", "砂锅", "肥牛砂锅", "暖胃", "22.00", 30},
                {"砂锅拌饭", "汤", "泡菜汤", "酸辣开胃", "12.00", 30},

                {"轻食沙拉", "沙拉", "鸡胸沙拉", "约 320 大卡", "18.00", 25},
                {"轻食沙拉", "沙拉", "牛油果沙拉", "约 380 大卡", "22.00", 20},
                {"轻食沙拉", "主食", "全麦三明治", "低脂", "15.00", 20},

                {"豆浆油条铺", "早餐", "现磨豆浆", "无糖可选", "3.00", 100},
                {"豆浆油条铺", "早餐", "油条", "现炸", "2.50", 100},
                {"豆浆油条铺", "早餐", "茶叶蛋", "卤足六小时", "2.00", 80},
                {"豆浆油条铺", "早餐", "煎饼果子", "加蛋加肠", "8.00", 60},

                {"包子粥铺", "包子", "鲜肉包", "皮薄馅大", "2.50", 120},
                {"包子粥铺", "包子", "香菇菜包", "素馅", "2.00", 100},
                {"包子粥铺", "粥", "小米粥", "熬足一小时", "3.00", 80},
                {"包子粥铺", "粥", "皮蛋瘦肉粥", "绵密", "6.00", 60},

                {"小炒精品", "小炒", "小炒黄牛肉", "下饭神器", "32.00", 25},
                {"小炒精品", "素菜", "蒜蓉西兰花", "清淡", "16.00", 30},
                {"小炒精品", "汤", "番茄蛋汤", "开胃", "10.00", 30},

                {"养生汤馆", "汤品", "排骨玉米汤", "清甜", "18.00", 25},
                {"养生汤馆", "汤品", "老鸭汤", "沙参玉竹", "22.00", 20},
                {"养生汤馆", "汤品", "山药排骨汤", "健脾", "20.00", 20},

                {"长沙米粉", "米粉", "牛肉米粉", "码子现炒", "14.00", 40},
                {"长沙米粉", "米粉", "酸辣米粉", "够味", "12.00", 40},
                {"长沙米粉", "小食", "卤蛋", "入味", "3.00", 60},

                {"螺蛳粉专门店", "米粉", "经典螺蛳粉", "加酸笋", "16.00", 40},
                {"螺蛳粉专门店", "米粉", "加腐竹螺蛳粉", "料足", "19.00", 30},
                {"螺蛳粉专门店", "小食", "单点酸笋", "重口味", "3.00", 30},
        };

        Map<String, Long> shopIds = new LinkedHashMap<>();
        for (long sid : NEW_SHOP_IDS) {
            shopIds.put(shopName(sid), sid);
        }
        Map<String, Long> categoryIds = new HashMap<>();

        String catSql = "INSERT INTO dish_category (shop_id, name, sort_order) VALUES (?,?,?)";
        String dishSql = "INSERT INTO dish (shop_id, category_id, name, description, image, price, stock, status,"
                + " sales_count, created_at, updated_at) VALUES (?,?,?,?,NULL,?,?,'ON_SALE',0,?,?)";

        for (Object[] m : menu) {
            long shopId = shopIds.get((String) m[0]);
            String catKey = shopId + "/" + m[1];
            Long catId = categoryIds.get(catKey);
            if (catId == null) {
                try (PreparedStatement p = c.prepareStatement(catSql, Statement.RETURN_GENERATED_KEYS)) {
                    p.setLong(1, shopId);
                    p.setString(2, (String) m[1]);
                    p.setInt(3, categoryIds.size() + 1);
                    p.executeUpdate();
                    catId = key(p);
                    categoryIds.put(catKey, catId);
                }
            }
            try (PreparedStatement p = c.prepareStatement(dishSql, Statement.RETURN_GENERATED_KEYS)) {
                p.setLong(1, shopId);
                p.setLong(2, catId);
                p.setString(3, (String) m[2]);
                p.setString(4, (String) m[3]);
                p.setBigDecimal(5, new BigDecimal((String) m[4]));
                p.setInt(6, (Integer) m[5]);
                p.setTimestamp(7, Timestamp.valueOf(NOW.minusDays(24)));
                p.setTimestamp(8, Timestamp.valueOf(NOW.minusDays(24)));
                p.executeUpdate();
                DISHES.computeIfAbsent(shopId, k -> new ArrayList<>())
                        .add(new DishRow(key(p), (String) m[2], new BigDecimal((String) m[4])));
            }
        }
    }

    // ------------------------------------------------------------------ orders

    static int insertOrders() throws SQLException {
        // 川味小厨（shop 1）的菜品单独取，让主力商家有足够数据
        List<DishRow> shop1Dishes = new ArrayList<>();
        try (Statement s = c.createStatement();
             ResultSet r = s.executeQuery(
                     "SELECT id, name, price FROM dish WHERE shop_id = 1 AND status='ON_SALE' ORDER BY id")) {
            while (r.next()) {
                shop1Dishes.add(new DishRow(r.getLong(1), r.getString(2), r.getBigDecimal(3)));
            }
        }
        long shop1Merchant = 0;
        try (Statement s = c.createStatement();
             ResultSet r = s.executeQuery("SELECT merchant_id FROM shop WHERE id = 1")) {
            if (r.next()) shop1Merchant = r.getLong(1);
        }
        // 商家账号 id 也拿来当"店主"，这里只需要能通过外键
        long[] studentPool = {student1Id, student2Id, student3Id, teacherId};

        // 状态分布：60 单
        List<String> plan = new ArrayList<>();
        plan.addAll(Collections.nCopies(28, "COMPLETED"));
        plan.addAll(Collections.nCopies(7, "PAID"));
        plan.addAll(Collections.nCopies(6, "ACCEPTED"));
        plan.addAll(Collections.nCopies(4, "READY"));
        plan.addAll(Collections.nCopies(4, "PENDING_PAYMENT"));
        plan.addAll(Collections.nCopies(6, "CANCELLED"));
        plan.addAll(Collections.nCopies(5, "REFUNDED"));
        Collections.shuffle(plan, RND);

        String orderSql = "INSERT INTO orders (order_no, account_id, shop_id, order_type, address_snapshot,"
                + " total_amount, status, remark, pickup_code, created_at, paid_at, accepted_at, ready_at,"
                + " completed_at, cancelled_at, cancel_reason) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)";
        String itemSql = "INSERT INTO order_item (order_id, dish_id, dish_name, dish_price, quantity, subtotal)"
                + " VALUES (?,?,?,?,?,?)";

        int count = 0;
        for (String status : plan) {
            boolean mainShop = RND.nextDouble() < 0.62;   // 62% 落在川味小厨
            long shopId;
            List<DishRow> pool;
            if (mainShop) {
                shopId = 1L;
                pool = shop1Dishes;
            } else {
                shopId = NEW_SHOP_IDS.get(RND.nextInt(NEW_SHOP_IDS.size()));
                pool = DISHES.get(shopId);
                if (pool == null || pool.isEmpty()) {
                    shopId = 1L;
                    pool = shop1Dishes;
                }
            }

            int itemCount = 1 + RND.nextInt(Math.min(4, pool.size()));
            List<DishRow> picked = new ArrayList<>(pool);
            Collections.shuffle(picked, RND);
            picked = picked.subList(0, itemCount);

            List<Line> lines = new ArrayList<>();
            BigDecimal total = BigDecimal.ZERO;
            for (DishRow d : picked) {
                int qty = 1 + RND.nextInt(3);
                total = total.add(d.price().multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.HALF_UP));
                lines.add(new Line(d, qty));
            }

            LocalDateTime created = orderTime(status);
            LocalDateTime paid = null, accepted = null, ready = null, completed = null, cancelled = null;
            String cancelReason = null;
            boolean delivery = RND.nextDouble() < 0.3;

            switch (status) {
                case "PENDING_PAYMENT" -> { }
                case "CANCELLED" -> {
                    cancelled = created.plusMinutes(2 + RND.nextInt(9));
                    cancelReason = "用户主动取消";
                }
                case "REFUNDED" -> {
                    paid = created.plusMinutes(1 + RND.nextInt(3));
                    cancelled = paid.plusMinutes(4 + RND.nextInt(20));
                    cancelReason = "商家备料不足，已原路退款";
                }
                case "PAID" -> paid = created.plusMinutes(1 + RND.nextInt(3));
                case "ACCEPTED" -> {
                    paid = created.plusMinutes(1 + RND.nextInt(3));
                    accepted = paid.plusMinutes(2 + RND.nextInt(6));
                }
                case "READY" -> {
                    paid = created.plusMinutes(1 + RND.nextInt(3));
                    accepted = paid.plusMinutes(2 + RND.nextInt(6));
                    ready = accepted.plusMinutes(8 + RND.nextInt(12));
                }
                case "COMPLETED" -> {
                    paid = created.plusMinutes(1 + RND.nextInt(3));
                    accepted = paid.plusMinutes(2 + RND.nextInt(6));
                    ready = accepted.plusMinutes(8 + RND.nextInt(12));
                    completed = ready.plusMinutes(4 + RND.nextInt(10));
                }
                default -> throw new IllegalStateException(status);
            }

            long accountId = studentPool[RND.nextInt(studentPool.length)];
            long orderId;
            try (PreparedStatement p = c.prepareStatement(orderSql, Statement.RETURN_GENERATED_KEYS)) {
                p.setString(1, nextOrderNo(created));
                p.setLong(2, accountId);
                p.setLong(3, shopId);
                p.setString(4, delivery ? "DELIVERY" : "PICKUP");
                p.setString(5, delivery ? "东校区 紫荆公寓 6 号楼 412" : null);
                p.setBigDecimal(6, total);
                p.setString(7, status);
                p.setString(8, RND.nextDouble() < 0.25 ? "少辣，不要香菜" : null);
                p.setString(9, delivery ? null : String.format("%04d", 1000 + RND.nextInt(9000)));
                p.setTimestamp(10, Timestamp.valueOf(created));
                p.setTimestamp(11, ts(paid));
                p.setTimestamp(12, ts(accepted));
                p.setTimestamp(13, ts(ready));
                p.setTimestamp(14, ts(completed));
                p.setTimestamp(15, ts(cancelled));
                p.setString(16, cancelReason);
                p.executeUpdate();
                orderId = key(p);
                NEW_ORDER_IDS.add(orderId);
            }
            for (Line line : lines) {
                DishRow d = line.dish();
                int qty = line.qty();
                BigDecimal sub = d.price().multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.HALF_UP);
                try (PreparedStatement p = c.prepareStatement(itemSql)) {
                    p.setLong(1, orderId);
                    p.setLong(2, d.id());
                    p.setString(3, d.name());
                    p.setBigDecimal(4, d.price());
                    p.setInt(5, qty);
                    p.setBigDecimal(6, sub);
                    p.executeUpdate();
                }
            }
            // 待支付订单占用库存，与后端下单逻辑保持一致
            if ("PENDING_PAYMENT".equals(status)) {
                for (Line line : lines) {
                    try (PreparedStatement p = c.prepareStatement(
                            "UPDATE dish SET stock = GREATEST(stock - ?, 0) WHERE id = ?")) {
                        p.setInt(1, line.qty());
                        p.setLong(2, line.dish().id());
                        p.executeUpdate();
                    }
                }
            }
            count++;
        }
        System.out.println("[INFO] main shop merchant id = " + shop1Merchant);
        return count;
    }

    /** 下单时间：四成落在午晚高峰，其余分散；今天的单必须落在营业时段且已走完流程。 */
    static LocalDateTime orderTime(String status) {
        if ("PENDING_PAYMENT".equals(status)) {
            return NOW.minusMinutes(2 + RND.nextInt(10));
        }
        // 约 18% 落在今天，保证看板"今天"不是空白
        int daysAgo = RND.nextDouble() < 0.18 ? 0 : 1 + RND.nextInt(29);
        if (daysAgo == 0) {
            // 今天：从 8:00 到现在之间取点，至少回退 40 分钟，保证后续状态都发生在过去
            int span = Math.max(60, NOW.getHour() * 60 + NOW.getMinute() - 8 * 60);
            LocalDateTime t = NOW.minusMinutes(40 + RND.nextInt(span));
            if (t.getHour() >= 8) return t;
            daysAgo = 1;
        }
        LocalDate day = NOW.toLocalDate().minusDays(daysAgo);
        double p = RND.nextDouble();
        int hour = p < 0.38 ? 11 + RND.nextInt(3) : p < 0.78 ? 17 + RND.nextInt(3) : 8 + RND.nextInt(11);
        return day.atTime(hour, RND.nextInt(60), RND.nextInt(60));
    }

    static String nextOrderNo(LocalDateTime created) {
        for (int i = 0; i < 200; i++) {
            String no = "CO" + created.format(NO_FMT) + String.format("%04d", 1000 + RND.nextInt(9000));
            if (USED_ORDER_NO.add(no)) return no;
        }
        throw new IllegalStateException("order no exhausted");
    }

    static void refreshSalesCount() throws SQLException {
        try (Statement s = c.createStatement()) {
            s.executeUpdate("UPDATE dish d SET d.sales_count = ("
                    + " SELECT COALESCE(SUM(oi.quantity),0) FROM order_item oi"
                    + " JOIN orders o ON o.id = oi.order_id"
                    + " WHERE oi.dish_id = d.id AND o.status IN ('PAID','ACCEPTED','READY','COMPLETED'))");
        }
    }

    /** 写出本次插入的 id 清单：清理程序只认这个文件，绝不按 id 范围猜。 */
    static void writeIdFile() throws Exception {
        StringBuilder sb = new StringBuilder();
        for (long id : NEW_ORDER_IDS) sb.append("ORDER ").append(id).append('\n');
        for (long id : NEW_SHOP_IDS) sb.append("SHOP ").append(id).append('\n');
        for (long id : NEW_RESTAURANT_IDS) sb.append("RESTAURANT ").append(id).append('\n');
        for (long id : NEW_ACCOUNT_IDS) sb.append("ACCOUNT ").append(id).append('\n');
        java.nio.file.Files.writeString(java.nio.file.Path.of("tools/seed-ids.txt"), sb.toString());
        System.out.println("[OK] id list -> seed-ids.txt (" + (NEW_ORDER_IDS.size() + NEW_SHOP_IDS.size()
                + NEW_RESTAURANT_IDS.size() + NEW_ACCOUNT_IDS.size()) + " ids)");
    }

    // ------------------------------------------------------------------ utils

    static boolean exists(String sql) throws SQLException {
        try (Statement s = c.createStatement(); ResultSet r = s.executeQuery(sql)) {
            return r.next();
        }
    }

    static long idOfAccount(String username) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("SELECT id FROM account WHERE username=?")) {
            p.setString(1, username);
            try (ResultSet r = p.executeQuery()) {
                if (!r.next()) throw new SQLException("account not found: " + username);
                return r.getLong(1);
            }
        }
    }

    static String shopName(long shopId) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("SELECT name FROM shop WHERE id=?")) {
            p.setLong(1, shopId);
            try (ResultSet r = p.executeQuery()) {
                if (!r.next()) throw new SQLException("shop not found: " + shopId);
                return r.getString(1);
            }
        }
    }

    static long key(PreparedStatement p) throws SQLException {
        try (ResultSet r = p.getGeneratedKeys()) {
            if (!r.next()) throw new SQLException("no generated key");
            return r.getLong(1);
        }
    }

    static Timestamp ts(LocalDateTime t) {
        return t == null ? null : Timestamp.valueOf(t);
    }
}
