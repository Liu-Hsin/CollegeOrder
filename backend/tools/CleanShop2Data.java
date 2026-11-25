import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 清理 SeedShop2 / SeedShop2Dishes 造的数据（订单 + 菜品 + 分类），只删清单里的 id。
 *
 * 清单文件：
 *   tools/shop2-seed-ids.txt   ← ORDER 行（SeedShop2 生成）
 *   tools/shop2-dish-ids.txt   ← CATEGORY / DISH 行（SeedShop2Dishes 生成）
 * 两个文件都不存在时直接拒绝执行——绝不用 "id > N" 这种范围条件。
 *
 * 用法（在 backend 目录下执行）：
 *   set -a && . ./.env && set +a
 *   java -cp "$HOME/.m2/repository/com/mysql/mysql-connector-j/26.10.0/mysql-connector-j-26.10.0.jar" tools/CleanShop2Data.java
 */
public class CleanShop2Data {

    public static void main(String[] args) throws Exception {
        List<Long> orderIds = readIds("tools/shop2-seed-ids.txt", "ORDER");
        List<Long> dishIds = readIds("tools/shop2-dish-ids.txt", "DISH");
        List<Long> categoryIds = readIds("tools/shop2-dish-ids.txt", "CATEGORY");

        if (orderIds.isEmpty() && dishIds.isEmpty() && categoryIds.isEmpty()) {
            System.out.println("[ABORT] 清单为空，拒绝执行删除。");
            return;
        }

        String url = "jdbc:mysql://" + System.getenv("DB_HOST") + ":" + System.getenv("DB_PORT")
                + "/" + System.getenv("DB_NAME")
                + "?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf8&allowPublicKeyRetrieval=true";
        try (Connection c = DriverManager.getConnection(url, System.getenv("DB_USERNAME"), System.getenv("DB_PASSWORD"))) {
            c.setAutoCommit(false);
            try (Statement s = c.createStatement()) {
                // 1) 订单与明细
                if (!orderIds.isEmpty()) {
                    String in = csv(orderIds);
                    int items = s.executeUpdate("DELETE FROM order_item WHERE order_id IN (" + in + ")");
                    int orders = s.executeUpdate("DELETE FROM orders WHERE id IN (" + in + ")");
                    System.out.println("[OK] order_item -" + items + " 行，orders -" + orders + " 行");
                }

                // 2) 菜品：先排除仍被其它订单引用的，避免破坏真实订单
                if (!dishIds.isEmpty()) {
                    String in = csv(dishIds);
                    List<Long> referenced = queryIds(s,
                            "SELECT DISTINCT dish_id FROM order_item WHERE dish_id IN (" + in + ")");
                    List<Long> deletable = dishIds.stream().filter(id -> !referenced.contains(id))
                            .collect(Collectors.toList());
                    if (!referenced.isEmpty()) {
                        System.out.println("[WARN] 以下菜品仍被订单引用，跳过不删：" + referenced);
                    }
                    if (!deletable.isEmpty()) {
                        int n = s.executeUpdate("DELETE FROM dish WHERE id IN (" + csv(deletable) + ")");
                        System.out.println("[OK] dish -" + n + " 行");
                    }
                }

                // 3) 分类：只删已经没有菜品的
                if (!categoryIds.isEmpty()) {
                    String in = csv(categoryIds);
                    List<Long> stillUsed = queryIds(s,
                            "SELECT DISTINCT category_id FROM dish WHERE category_id IN (" + in + ")");
                    List<Long> deletable = categoryIds.stream().filter(id -> !stillUsed.contains(id))
                            .collect(Collectors.toList());
                    if (!stillUsed.isEmpty()) {
                        System.out.println("[WARN] 以下分类下还有菜品，跳过不删：" + stillUsed);
                    }
                    if (!deletable.isEmpty()) {
                        int n = s.executeUpdate("DELETE FROM dish_category WHERE id IN (" + csv(deletable) + ")");
                        System.out.println("[OK] dish_category -" + n + " 行");
                    }
                }
            }
            c.commit();
        }
    }

    static List<Long> readIds(String file, String prefix) throws Exception {
        Path p = Path.of(file);
        List<Long> ids = new ArrayList<>();
        if (!Files.exists(p)) return ids;
        for (String line : Files.readAllLines(p)) {
            String t = line.trim();
            if (t.startsWith(prefix + " ")) ids.add(Long.parseLong(t.substring(prefix.length() + 1).trim()));
        }
        return ids;
    }

    static List<Long> queryIds(Statement s, String sql) throws SQLException {
        List<Long> ids = new ArrayList<>();
        try (ResultSet r = s.executeQuery(sql)) {
            while (r.next()) ids.add(r.getLong(1));
        }
        return ids;
    }

    static String csv(List<Long> ids) {
        return ids.stream().map(String::valueOf).collect(Collectors.joining(","));
    }
}
