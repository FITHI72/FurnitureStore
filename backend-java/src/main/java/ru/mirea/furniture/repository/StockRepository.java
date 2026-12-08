package ru.mirea.furniture.repository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.mirea.furniture.domain.PlaceType;
import ru.mirea.furniture.domain.StockPlace;

/** Остатки товара по местам хранения. */
@Repository
public class StockRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public StockRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Места хранения по товарам; forUpdate блокирует строки остатков до конца транзакции. */
    public Map<Long, List<StockPlace>> places(Collection<Long> productIds, boolean forUpdate) {
        Map<Long, List<StockPlace>> result = new HashMap<>();
        if (productIds.isEmpty()) {
            return result;
        }
        String sql = """
                SELECT s.product_id, s.warehouse_id, w.type, s.quantity - s.reserved AS free
                FROM stock s JOIN warehouse w ON w.id = s.warehouse_id
                WHERE s.product_id IN (:ids)
                ORDER BY s.product_id, s.warehouse_id
                """ + (forUpdate ? " FOR UPDATE OF s" : "");
        jdbc.query(sql, Map.of("ids", productIds), rs -> {
            result.computeIfAbsent(rs.getLong("product_id"), k -> new ArrayList<>())
                    .add(new StockPlace(rs.getLong("warehouse_id"), PlaceType.fromCode(rs.getString("type")),
                            rs.getInt("free")));
        });
        return result;
    }

    public void reserve(long productId, long warehouseId, int quantity) {
        jdbc.update("UPDATE stock SET reserved = reserved + :q WHERE product_id = :p AND warehouse_id = :w",
                Map.of("q", quantity, "p", productId, "w", warehouseId));
    }

    /** Снять резерв по всем позициям заказа (отмена). */
    public void releaseOrder(long orderId) {
        jdbc.update("""
                UPDATE stock s SET reserved = s.reserved - oi.quantity
                FROM order_item oi
                WHERE oi.order_id = :id AND s.product_id = oi.product_id AND s.warehouse_id = oi.warehouse_id
                """, Map.of("id", orderId));
    }

    /** Списать товар заказа со склада: уменьшить и остаток, и резерв (отгрузка). */
    public void shipOrder(long orderId) {
        jdbc.update("""
                UPDATE stock s SET quantity = s.quantity - oi.quantity, reserved = s.reserved - oi.quantity
                FROM order_item oi
                WHERE oi.order_id = :id AND s.product_id = oi.product_id AND s.warehouse_id = oi.warehouse_id
                """, Map.of("id", orderId));
    }

    /** Поступление товара на склад (с резервом под заказ или без). */
    public void receive(long productId, long warehouseId, int quantity, int reserve) {
        jdbc.update("""
                INSERT INTO stock (product_id, warehouse_id, quantity, reserved) VALUES (:p, :w, :q, :r)
                ON CONFLICT (product_id, warehouse_id) DO UPDATE
                SET quantity = stock.quantity + EXCLUDED.quantity, reserved = stock.reserved + EXCLUDED.reserved
                """, Map.of("p", productId, "w", warehouseId, "q", quantity, "r", reserve));
    }

    public long centralWarehouseId() {
        Long id = jdbc.queryForObject("SELECT id FROM warehouse WHERE type = 'warehouse' ORDER BY id LIMIT 1",
                Map.of(), Long.class);
        return id == null ? 0 : id;
    }
}
