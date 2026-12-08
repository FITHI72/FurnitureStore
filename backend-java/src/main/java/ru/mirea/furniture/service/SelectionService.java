package ru.mirea.furniture.service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.mirea.furniture.common.ConflictException;
import ru.mirea.furniture.common.Money;
import ru.mirea.furniture.common.NotFoundException;
import ru.mirea.furniture.common.Rows;
import ru.mirea.furniture.repository.ProductRepository;
import ru.mirea.furniture.stock.ItemRequest;

/** Подборки товаров, которые консультант формирует на планшете. */
@Service
public class SelectionService {

    private final NamedParameterJdbcTemplate jdbc;
    private final ProductRepository products;

    public SelectionService(NamedParameterJdbcTemplate jdbc, ProductRepository products) {
        this.jdbc = jdbc;
        this.products = products;
    }

    @Transactional
    public Map<String, Object> create(List<ItemRequest> items, long consultantId) {
        Long id = jdbc.queryForObject("SELECT nextval(pg_get_serial_sequence('selection', 'id'))", Map.of(),
                Long.class);
        String code = String.format("П-%04d", id);
        jdbc.update("INSERT INTO selection (id, code, consultant_id) VALUES (:id, :code, :consultant)",
                Map.of("id", id, "code", code, "consultant", consultantId));
        saveItems(id, items);
        return detail(code);
    }

    public List<Map<String, Object>> list(String status) {
        Map<String, Object> params = new HashMap<>();
        params.put("status", status);
        return Rows.normalize(jdbc.queryForList("""
                SELECT s.id, s.code, s.status, s.created_at, e.full_name AS consultant,
                       COUNT(si.product_id) AS positions, COALESCE(SUM(p.price * si.quantity), 0) AS subtotal
                FROM selection s
                JOIN employee e ON e.id = s.consultant_id
                LEFT JOIN selection_item si ON si.selection_id = s.id
                LEFT JOIN product p ON p.id = si.product_id
                WHERE (CAST(:status AS text) IS NULL OR s.status = :status)
                GROUP BY s.id, e.full_name ORDER BY s.created_at DESC LIMIT 100
                """, params));
    }

    public Map<String, Object> detail(String code) {
        Map<String, Object> sel = Rows.normalize(jdbc.queryForList("""
                SELECT s.id, s.code, s.status, s.created_at, e.full_name AS consultant
                FROM selection s JOIN employee e ON e.id = s.consultant_id WHERE s.code = :code
                """, Map.of("code", code)).stream().findFirst()
                .orElseThrow(() -> new NotFoundException("Подборка не найдена")));
        List<Map<String, Object>> items = Rows.normalize(jdbc.queryForList("""
                SELECT si.product_id, p.sku, p.name, p.price, si.quantity, p.price * si.quantity AS sum
                FROM selection_item si JOIN product p ON p.id = si.product_id
                WHERE si.selection_id = :id ORDER BY p.name
                """, Map.of("id", sel.get("id"))));
        sel.put("items", items);
        sel.put("subtotal", Money.of(items.stream().map(i -> (BigDecimal) i.get("sum"))
                .reduce(BigDecimal.ZERO, BigDecimal::add)));
        return sel;
    }

    @Transactional
    public Map<String, Object> updateItems(String code, List<ItemRequest> items) {
        saveItems(lockOpen(code), items);
        return detail(code);
    }

    @Transactional
    public Map<String, Object> cancel(String code) {
        jdbc.update("UPDATE selection SET status = 'cancelled' WHERE id = :id", Map.of("id", lockOpen(code)));
        return detail(code);
    }

    /** Подборку можно менять, пока она открыта или передана на кассу. */
    private long lockOpen(String code) {
        Map<String, Object> sel = jdbc.queryForList("SELECT id, status FROM selection WHERE code = :code FOR UPDATE",
                Map.of("code", code)).stream().findFirst()
                .orElseThrow(() -> new NotFoundException("Подборка не найдена"));
        String status = (String) sel.get("status");
        if (!"open".equals(status) && !"transferred".equals(status)) {
            throw new ConflictException("INVALID_STATUS", "Подборка в статусе «" + status + "» не может быть изменена");
        }
        return ((Number) sel.get("id")).longValue();
    }

    private void saveItems(long selectionId, List<ItemRequest> items) {
        products.findByIds(items.stream().map(ItemRequest::productId).toList());
        jdbc.update("DELETE FROM selection_item WHERE selection_id = :id", Map.of("id", selectionId));
        for (ItemRequest item : items) {
            jdbc.update("INSERT INTO selection_item (selection_id, product_id, quantity) VALUES (:s, :p, :q)",
                    Map.of("s", selectionId, "p", item.productId(), "q", item.quantity()));
        }
    }
}
