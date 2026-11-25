import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.util.*;

/**
 * 按 tools/seed-ids.txt 精确删除 SeedExtra 插入的数据，不碰任何原有记录。
 * 文件不存在时直接拒绝执行——绝不再用 "id > N" 这种范围条件。
 *
 * 用法（在 backend 目录下执行）：
 *   set -a && . ./.env && set +a
 *   java -cp "$HOME/.m2/repository/com/mysql/mysql-connector-j/26.10.0/mysql-connector-j-26.10.0.jar" tools/CleanSeed.java
 */
public class CleanSeed {
    public static void main(String[] args) throws Exception {
        Path file = Path.of("tools/seed-ids.txt");
        if (!Files.exists(file)) {
            System.out.println("[ABORT] seed-ids.txt not found - refuse to guess what to delete.");
            return;
        }
        Map<String, List<Long>> ids = new HashMap<>();
        for (String line : Files.readAllLines(file)) {
            line = line.trim();
            if (line.isEmpty()) continue;
            String[] parts = line.split("\\s+");
            ids.computeIfAbsent(parts[0], k -> new ArrayList<>()).add(Long.parseLong(parts[1]));
        }
        System.out.println("[INFO] ids: " + ids.entrySet().stream()
                .map(e -> e.getKey() + "=" + e.getValue().size()).reduce((a, b) -> a + " " + b).orElse("none"));

        String url = "jdbc:mysql://" + System.getenv("DB_HOST") + ":" + System.getenv("DB_PORT")
                + "/" + System.getenv("DB_NAME")
                + "?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf8&allowPublicKeyRetrieval=true";
        try (Connection c = DriverManager.getConnection(url, System.getenv("DB_USERNAME"), System.getenv("DB_PASSWORD"))) {
            c.setAutoCommit(false);
            int total = 0;
            total += delete(c, "DELETE FROM order_item WHERE order_id IN (%s)", ids.get("ORDER"));
            total += delete(c, "DELETE FROM orders WHERE id IN (%s)", ids.get("ORDER"));
            total += delete(c, "DELETE FROM dish WHERE shop_id IN (%s)", ids.get("SHOP"));
            total += delete(c, "DELETE FROM dish_category WHERE shop_id IN (%s)", ids.get("SHOP"));
            total += delete(c, "DELETE FROM shop WHERE id IN (%s)", ids.get("SHOP"));
            total += delete(c, "DELETE FROM restaurant WHERE id IN (%s)", ids.get("RESTAURANT"));
            total += delete(c, "DELETE FROM account WHERE id IN (%s)", ids.get("ACCOUNT"));
            try (Statement s = c.createStatement()) {
                s.executeUpdate("UPDATE dish d SET d.sales_count = ("
                        + " SELECT COALESCE(SUM(oi.quantity),0) FROM order_item oi"
                        + " JOIN orders o ON o.id = oi.order_id"
                        + " WHERE oi.dish_id = d.id AND o.status IN ('PAID','ACCEPTED','READY','COMPLETED'))");
            }
            c.commit();
            System.out.println("[OK] deleted rows = " + total);
        }
    }

    static int delete(Connection c, String sqlTemplate, List<Long> ids) throws SQLException {
        if (ids == null || ids.isEmpty()) return 0;
        String sql = String.format(sqlTemplate, String.join(",", Collections.nCopies(ids.size(), "?")));
        try (PreparedStatement p = c.prepareStatement(sql)) {
            for (int i = 0; i < ids.size(); i++) p.setLong(i + 1, ids.get(i));
            int n = p.executeUpdate();
            System.out.println("[DEL] " + n + "  <- " + sqlTemplate.substring(0, Math.min(46, sqlTemplate.length())));
            return n;
        }
    }
}
