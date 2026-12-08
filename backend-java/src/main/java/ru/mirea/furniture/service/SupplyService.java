package ru.mirea.furniture.service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.mirea.furniture.common.ConflictException;
import ru.mirea.furniture.common.NotFoundException;
import ru.mirea.furniture.common.Rows;
import ru.mirea.furniture.domain.OrderStatus;
import ru.mirea.furniture.repository.StockRepository;

/** Заявки поставщикам, поступление товара и остатки. */
@Service
public class SupplyService {

    private final NamedParameterJdbcTemplate jdbc;
    private final StockRepository stock;
    private final OrderService orders;

    public SupplyService(NamedParameterJdbcTemplate jdbc, StockRepository stock, OrderService orders) {
        this.jdbc = jdbc;
        this.stock = stock;
        this.orders = orders;
    }

    public List<Map<String, Object>> list(String status) {
        Map<String, Object> params = new HashMap<>();
        params.put("status", status == null || status.isBlank() ? null : status);
        return Rows.normalize(jdbc.queryForList("""
                SELECT sr.id, sr.order_id, o.number AS order_number, sr.product_id, p.sku, p.name, sr.quantity,
                       s.name AS supplier, sr.created_at, sr.expected_date, sr.status
                FROM supply_request sr JOIN product p ON p.id = sr.product_id
                JOIN supplier s ON s.id = sr.supplier_id
                LEFT JOIN orders o ON o.id = sr.order_id
                WHERE (CAST(:status AS text) IS NULL OR sr.status = :status)
                ORDER BY sr.expected_date
                """, params));
    }

    @Transactional
    public Map<String, Object> receive(long requestId) {
        Map<String, Object> req = jdbc.queryForList("SELECT * FROM supply_request WHERE id = :id FOR UPDATE",
                Map.of("id", requestId)).stream().findFirst()
                .orElseThrow(() -> new NotFoundException("Заявка не найдена"));
        String reqStatus = (String) req.get("status");
        if (!"created".equals(reqStatus) && !"sent".equals(reqStatus)) {
            throw new ConflictException("INVALID_STATUS", "Заявка уже в статусе «" + reqStatus + "»");
        }
        long productId = ((Number) req.get("product_id")).longValue();
        int quantity = ((Number) req.get("quantity")).intValue();
        Long orderId = req.get("order_id") == null ? null : ((Number) req.get("order_id")).longValue();
        long central = stock.centralWarehouseId();

        Map<String, Object> order = orderId == null ? null : jdbc.queryForList(
                "SELECT id, status, total FROM orders WHERE id = :id FOR UPDATE", Map.of("id", orderId))
                .stream().findFirst().orElse(null);
        boolean reserve = order != null && !"cancelled".equals(order.get("status"));

        stock.receive(productId, central, quantity, reserve ? quantity : 0);
        jdbc.update("UPDATE supply_request SET status = 'received' WHERE id = :id", Map.of("id", requestId));
        if (reserve) {
            // позиция заказа теперь обеспечена товаром с центрального склада
            jdbc.update("""
                    UPDATE order_item SET warehouse_id = :w
                    WHERE order_id = :o AND product_id = :p AND warehouse_id IS NULL
                    """, Map.of("w", central, "o", orderId, "p", productId));
            if ("awaiting_supply".equals(order.get("status")) && !orders.hasMissingItems(orderId)) {
                OrderStatus status = OrderStatus.afterSupply((BigDecimal) order.get("total"),
                        orders.paidTotal(orderId));
                jdbc.update("UPDATE orders SET status = :s WHERE id = :id",
                        Map.of("s", status.code(), "id", orderId));
            }
        }
        return Rows.normalize(jdbc.queryForMap("SELECT * FROM supply_request WHERE id = :id",
                Map.of("id", requestId)));
    }

    public List<Map<String, Object>> stock(boolean lowOnly) {
        List<Map<String, Object>> rows = Rows.normalize(jdbc.queryForList("""
                SELECT p.id AS product_id, p.sku, p.name,
                       COALESCE(SUM(s.quantity) FILTER (WHERE w.type = 'showroom'), 0)::int AS showroom,
                       COALESCE(SUM(s.quantity) FILTER (WHERE w.type = 'warehouse'), 0)::int AS warehouse,
                       COALESCE(SUM(s.reserved), 0)::int AS reserved,
                       COALESCE(SUM(s.quantity - s.reserved), 0)::int AS available
                FROM product p LEFT JOIN stock s ON s.product_id = p.id LEFT JOIN warehouse w ON w.id = s.warehouse_id
                WHERE p.is_active GROUP BY p.id ORDER BY p.sku
                """, Map.of()));
        return lowOnly ? rows.stream().filter(r -> ((Number) r.get("available")).intValue() < 2).toList() : rows;
    }
}
