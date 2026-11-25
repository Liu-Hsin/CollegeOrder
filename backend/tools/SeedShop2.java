import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 往指定店铺（默认 shop 2「面食工坊」）插入一批演示订单，覆盖全部 7 种状态。
 *
 * 用法（在 backend 目录下执行，因为要读 .env）：
 *   set -a && . ./.env && set +a
 *   java -cp "$HOME/.m2/repository/com/mysql/mysql-connector-j/26.10.0/mysql-connector-j-26.10.0.jar" tools/SeedShop2.java [shopId] [count]
 *
 * 只插入 orders / order_item，不动店铺、菜品和账号。
 * 本次生成的订单 id 写入 tools/shop2-seed-ids.txt，
 * 清理时用 CleanShop2Orders（只删清单里的行，不按 id 范围猜）。
 */
public class SeedShop2 {

    static final Random RND = new Random(20261124_2L);
    static final DateTimeFormatter NO_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    static Connection c;
    static final LocalDateTime NOW = LocalDateTime.now();
    static final List<Long> NEW_ORDER_IDS = new ArrayList<>();
    static final Set<String> USED_ORDER_NO = new HashSet<>();

    record DishRow(long id, String name, BigDecimal price) {}

    record Line(DishRow dish, int qty) {}

    public static void main(String[] args) throws Exception {
        long shopId = args.length > 0 ? Long.parseLong(args[0]) : 2L;
        int total = args.length > 1 ? Integer.parseInt(args[1]) : 40;

        String url = "jdbc:mysql://" + System.getenv("DB_HOST") + ":" + System.getenv("DB_PORT")
                + "/" + System.getenv("DB_NAME")
                + "?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf8&allowPublicKeyRetrieval=true";
        c = DriverManager.getConnection(url, System.getenv("DB_USERNAME"), System.getenv("DB_PASSWORD"));
        c.setAutoCommit(false);
        try {
            String shopName = queryString("SELECT name FROM shop WHERE id=" + shopId);
            if (shopName == null) throw new IllegalStateException("店铺不存在: " + shopId);

            List<DishRow> pool = loadDishes(shopId);
            if (pool.isEmpty()) throw new IllegalStateException("该店铺没有在售菜品，无法造订单");
            loadExistingOrderNos();
            long[] accounts = loadAccounts();

            List<String> plan = buildPlan(total);
            Collections.shuffle(plan, RND);

            int inserted = 0;
            for (String status : plan) {
                insertOrder(shopId, status, pool, accounts);
                inserted++;
            }
            refreshSalesCount();
            c.commit();
            writeIdFile();
            System.out.println("[OK] shop=" + shopId + " " + shopName
                    + " 插入订单 " + inserted + " 笔（菜品 " + pool.size() + " 道）");
            System.out.println("[OK] id list -> tools/shop2-seed-ids.txt");
        } catch (Exception e) {
            c.rollback();
            throw e;
        } finally {
            c.close();
        }
    }

    /** 状态分布：完成占大头，其余均匀铺开，保证 7 种状态都能在列表里看到。 */
    static List<String> buildPlan(int total) {
        List<String> plan = new ArrayList<>();
        plan.addAll(Collections.nCopies(Math.max(1, Math.round(total * 0.45f)), "COMPLETED"));
        plan.addAll(Collections.nCopies(Math.max(1, Math.round(total * 0.10f)), "PAID"));
        plan.addAll(Collections.nCopies(Math.max(1, Math.round(total * 0.10f)), "ACCEPTED"));
        plan.addAll(Collections.nCopies(Math.max(1, Math.round(total * 0.075f)), "READY"));
        plan.addAll(Collections.nCopies(3, "PENDING_PAYMENT"));
        plan.addAll(Collections.nCopies(Math.max(1, Math.round(total * 0.10f)), "CANCELLED"));
        plan.addAll(Collections.nCopies(Math.max(1, Math.round(total * 0.10f)), "REFUNDED"));
        while (plan.size() < total) plan.add("COMPLETED");
        return plan.subList(0, total);
    }

    static void insertOrder(long shopId, String status, List<DishRow> pool, long[] accounts)
            throws SQLException {
        int itemCount = 1 + RND.nextInt(Math.min(3, pool.size()));
        List<DishRow> picked = new ArrayList<>(pool);
        Collections.shuffle(picked, RND);
        picked = picked.subList(0, itemCount);

        List<Line> lines = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (DishRow d : picked) {
            int qty = 1 + RND.nextInt(2);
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

        String orderSql = "INSERT INTO orders (order_no, account_id, shop_id, order_type, address_snapshot,"
                + " total_amount, status, remark, pickup_code, created_at, paid_at, accepted_at, ready_at,"
                + " completed_at, cancelled_at, cancel_reason) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)";
        String itemSql = "INSERT INTO order_item (order_id, dish_id, dish_name, dish_price, quantity, subtotal)"
                + " VALUES (?,?,?,?,?,?)";

        long orderId;
        try (PreparedStatement p = c.prepareStatement(orderSql, Statement.RETURN_GENERATED_KEYS)) {
            p.setString(1, nextOrderNo(created));
            p.setLong(2, accounts[RND.nextInt(accounts.length)]);
            p.setLong(3, shopId);
            p.setString(4, delivery ? "DELIVERY" : "PICKUP");
            p.setString(5, delivery ? deliveryAddress() : null);
            p.setBigDecimal(6, total);
            p.setString(7, status);
            p.setString(8, RND.nextDouble() < 0.3 ? remark() : null);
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
            BigDecimal sub = d.price().multiply(BigDecimal.valueOf(line.qty())).setScale(2, RoundingMode.HALF_UP);
            try (PreparedStatement p = c.prepareStatement(itemSql)) {
                p.setLong(1, orderId);
                p.setLong(2, d.id());
                p.setString(3, d.name());
                p.setBigDecimal(4, d.price());
                p.setInt(5, line.qty());
                p.setBigDecimal(6, sub);
                p.executeUpdate();
            }
        }
        // 待支付订单占用库存，与后端下单逻辑一致；其它状态视为已释放或已消耗不追扣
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
    }

    /**
     * 下单时间：30 天内随机，四成落在午晚高峰（让时段分布有形状）。
     * 待支付单往前 2~6 分钟，保证 15 分钟支付窗口还没过。
     */
    static LocalDateTime orderTime(String status) {
        if ("PENDING_PAYMENT".equals(status)) {
            return NOW.minusMinutes(2 + RND.nextInt(5));
        }
        // 约 20% 落在今天，保证看板「今天」有数据
        int daysAgo = RND.nextDouble() < 0.20 ? 0 : 1 + RND.nextInt(29);
        if (daysAgo == 0) {
            int minutesNow = NOW.getHour() * 60 + NOW.getMinute();
            int span = Math.max(60, minutesNow - 8 * 60);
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
        for (int i = 0; i < 300; i++) {
            String no = "CO" + created.format(NO_FMT) + String.format("%04d", 1000 + RND.nextInt(9000));
            if (USED_ORDER_NO.add(no)) return no;
        }
        throw new IllegalStateException("order no exhausted");
    }

    static String deliveryAddress() {
        String[] area = {"东校区", "西校区", "南校区", "北校区"};
        String[] building = {"紫荆公寓 6 号楼", "梧桐公寓 3 号楼", "梅园 2 号楼", "留学生公寓 A 座"};
        int room = 101 + RND.nextInt(500);
        return area[RND.nextInt(area.length)] + " " + building[RND.nextInt(building.length)] + " " + room;
    }

    static String remark() {
        String[] r = {"少辣，不要香菜", "面条煮软一点", "多放醋", "不要葱", "打包分开装"};
        return r[RND.nextInt(r.length)];
    }

    // ------------------------------------------------------------------ 读取

    static List<DishRow> loadDishes(long shopId) throws SQLException {
        List<DishRow> list = new ArrayList<>();
        try (PreparedStatement p = c.prepareStatement(
                "SELECT id, name, price FROM dish WHERE shop_id=? AND status='ON_SALE' ORDER BY id")) {
            p.setLong(1, shopId);
            try (ResultSet r = p.executeQuery()) {
                while (r.next()) list.add(new DishRow(r.getLong(1), r.getString(2), r.getBigDecimal(3)));
            }
        }
        return list;
    }

    static void loadExistingOrderNos() throws SQLException {
        try (Statement s = c.createStatement();
             ResultSet r = s.executeQuery("SELECT order_no FROM orders")) {
            while (r.next()) USED_ORDER_NO.add(r.getString(1));
        }
    }

    static long[] loadAccounts() throws SQLException {
        List<Long> ids = new ArrayList<>();
        try (Statement s = c.createStatement();
             ResultSet r = s.executeQuery(
                     "SELECT id FROM account WHERE username IN ('student1','student2','student3','teacher1') ORDER BY id")) {
            while (r.next()) ids.add(r.getLong(1));
        }
        if (ids.isEmpty()) throw new IllegalStateException("找不到可用的下单账号");
        long[] arr = new long[ids.size()];
        for (int i = 0; i < ids.size(); i++) arr[i] = ids.get(i);
        return arr;
    }

    static void refreshSalesCount() throws SQLException {
        try (Statement s = c.createStatement()) {
            s.executeUpdate("UPDATE dish d SET d.sales_count = ("
                    + " SELECT COALESCE(SUM(oi.quantity),0) FROM order_item oi"
                    + " JOIN orders o ON o.id = oi.order_id"
                    + " WHERE oi.dish_id = d.id AND o.status IN ('PAID','ACCEPTED','READY','COMPLETED'))");
        }
    }

    static void writeIdFile() throws Exception {
        StringBuilder sb = new StringBuilder();
        for (long id : NEW_ORDER_IDS) sb.append("ORDER ").append(id).append('\n');
        java.nio.file.Files.writeString(java.nio.file.Path.of("tools/shop2-seed-ids.txt"), sb.toString());
    }

    // ------------------------------------------------------------------ utils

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

    static Timestamp ts(LocalDateTime t) {
        return t == null ? null : Timestamp.valueOf(t);
    }
}
