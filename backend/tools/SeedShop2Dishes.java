import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 往指定店铺（默认 shop 2「面食工坊」）补一批菜品，缺分类时自动建分类。
 *
 * 用法（在 backend 目录下执行，因为要读 .env）：
 *   set -a && . ./.env && set +a
 *   java -cp "$HOME/.m2/repository/com/mysql/mysql-connector-j/26.10.0/mysql-connector-j-26.10.0.jar" tools/SeedShop2Dishes.java [shopId]
 *
 * 同店铺下按菜名判重：已存在的菜会跳过，可重复运行。
 * 本次新建的分类与菜品 id 写入 tools/shop2-dish-ids.txt，
 * 清理时用 CleanShop2Data（只删清单里的行，不按 id 范围猜）。
 */
public class SeedShop2Dishes {

    static Connection c;
    static final LocalDateTime NOW = LocalDateTime.now();
    static final List<Long> NEW_CATEGORY_IDS = new ArrayList<>();
    static final List<Long> NEW_DISH_IDS = new ArrayList<>();

    /** 分类, 菜名, 描述, 价格, 库存 */
    static final Object[][] MENU = {
            {"面食", "番茄鸡蛋面", "酸甜开胃，鸡蛋现炒", "13.00", 40},
            {"面食", "酸菜牛肉面", "自家腌酸菜，微酸解腻", "17.00", 35},
            {"面食", "油泼辣子面", "热油现泼，香而不燥", "14.00", 40},

            {"饺子馄饨", "鲜虾馄饨", "整只虾仁，皮薄透亮", "15.00", 30},
            {"饺子馄饨", "韭菜鸡蛋水饺", "素馅现包，12 只装", "11.00", 35},
            {"饺子馄饨", "三鲜水饺", "猪肉虾仁木耳", "14.00", 30},

            {"小菜", "凉拌木耳", "爽脆微酸", "6.00", 50},
            {"小菜", "卤牛肉", "牛腱卤足四小时", "20.00", 20},
            {"小菜", "拍黄瓜", "蒜香清爽", "5.00", 60},

            {"汤饮", "紫菜蛋花汤", "咸鲜暖胃", "4.00", 60},
            {"汤饮", "现磨豆浆", "无糖可选，当日现磨", "3.00", 80},
            {"汤饮", "冰镇酸梅汤", "自熬乌梅，解腻", "5.00", 50},
    };

    public static void main(String[] args) throws Exception {
        long shopId = args.length > 0 ? Long.parseLong(args[0]) : 2L;

        String url = "jdbc:mysql://" + System.getenv("DB_HOST") + ":" + System.getenv("DB_PORT")
                + "/" + System.getenv("DB_NAME")
                + "?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf8&allowPublicKeyRetrieval=true";
        c = DriverManager.getConnection(url, System.getenv("DB_USERNAME"), System.getenv("DB_PASSWORD"));
        c.setAutoCommit(false);
        try {
            String shopName = queryString("SELECT name FROM shop WHERE id=" + shopId);
            if (shopName == null) throw new IllegalStateException("店铺不存在: " + shopId);

            int added = 0, skipped = 0;
            for (Object[] m : MENU) {
                String category = (String) m[0];
                String name = (String) m[1];
                if (exists("SELECT 1 FROM dish WHERE shop_id=" + shopId + " AND name='" + name + "'")) {
                    System.out.println("  [SKIP] " + name + "（已存在）");
                    skipped++;
                    continue;
                }
                long categoryId = ensureCategory(shopId, category);
                long dishId = insertDish(shopId, categoryId, name, (String) m[2],
                        new BigDecimal((String) m[3]), (Integer) m[4]);
                NEW_DISH_IDS.add(dishId);
                System.out.println("  [ADD ] " + category + " / " + name + " ¥" + m[3] + " 库存 " + m[4] + " (dish=" + dishId + ")");
                added++;
            }
            c.commit();
            writeIdFile();
            System.out.println("[OK] shop=" + shopId + " " + shopName + " 新增菜品 " + added
                    + " 道，跳过 " + skipped + " 道，新建分类 " + NEW_CATEGORY_IDS.size() + " 个");
            System.out.println("[OK] id list -> tools/shop2-dish-ids.txt");
        } catch (Exception e) {
            c.rollback();
            throw e;
        } finally {
            c.close();
        }
    }

    static long ensureCategory(long shopId, String name) throws SQLException {
        try (PreparedStatement p = c.prepareStatement(
                "SELECT id FROM dish_category WHERE shop_id=? AND name=?")) {
            p.setLong(1, shopId);
            p.setString(2, name);
            try (ResultSet r = p.executeQuery()) {
                if (r.next()) return r.getLong(1);
            }
        }
        int nextSort = 1;
        try (PreparedStatement p = c.prepareStatement(
                "SELECT COALESCE(MAX(sort_order),0)+1 FROM dish_category WHERE shop_id=?")) {
            p.setLong(1, shopId);
            try (ResultSet r = p.executeQuery()) {
                if (r.next()) nextSort = r.getInt(1);
            }
        }
        try (PreparedStatement p = c.prepareStatement(
                "INSERT INTO dish_category (shop_id, name, sort_order) VALUES (?,?,?)",
                Statement.RETURN_GENERATED_KEYS)) {
            p.setLong(1, shopId);
            p.setString(2, name);
            p.setInt(3, nextSort);
            p.executeUpdate();
            long id = key(p);
            NEW_CATEGORY_IDS.add(id);
            return id;
        }
    }

    static long insertDish(long shopId, long categoryId, String name, String description,
                           BigDecimal price, int stock) throws SQLException {
        String sql = "INSERT INTO dish (shop_id, category_id, name, description, image, price, stock, status,"
                + " sales_count, created_at, updated_at) VALUES (?,?,?,?,NULL,?,?,'ON_SALE',0,?,?)";
        try (PreparedStatement p = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            p.setLong(1, shopId);
            p.setLong(2, categoryId);
            p.setString(3, name);
            p.setString(4, description);
            p.setBigDecimal(5, price);
            p.setInt(6, stock);
            p.setTimestamp(7, Timestamp.valueOf(NOW.minusDays(20)));
            p.setTimestamp(8, Timestamp.valueOf(NOW.minusDays(20)));
            p.executeUpdate();
            return key(p);
        }
    }

    static void writeIdFile() throws Exception {
        StringBuilder sb = new StringBuilder();
        for (long id : NEW_CATEGORY_IDS) sb.append("CATEGORY ").append(id).append('\n');
        for (long id : NEW_DISH_IDS) sb.append("DISH ").append(id).append('\n');
        java.nio.file.Files.writeString(java.nio.file.Path.of("tools/shop2-dish-ids.txt"), sb.toString());
    }

    // ------------------------------------------------------------------ utils

    static boolean exists(String sql) throws SQLException {
        try (Statement s = c.createStatement(); ResultSet r = s.executeQuery(sql)) {
            return r.next();
        }
    }

    static String queryString(String sql) throws SQLException {
        try (Statement s = c.createStatement(); ResultSet r = s.executeQuery(sql)) {
            return r.next() ? r.getString(1) : null;
        }
    }

    static long key(PreparedStatement p) throws SQLException {
        try (ResultSet r = p.getGeneratedKeys()) {
            if (!r.next()) throw new SQLException("no generated key");
            return r.getLong(1);
        }
    }
}
