package ru.mirea.furniture.service;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import ru.mirea.furniture.catalog.CatalogSearch;
import ru.mirea.furniture.catalog.PageResult;
import ru.mirea.furniture.catalog.ProductCriteria;
import ru.mirea.furniture.catalog.ProductSort;
import ru.mirea.furniture.common.NotFoundException;
import ru.mirea.furniture.common.Rows;
import ru.mirea.furniture.domain.Product;
import ru.mirea.furniture.repository.ProductRepository;

/** Каталог для планшета консультанта. */
@Service
public class CatalogService {

    private final NamedParameterJdbcTemplate jdbc;
    private final ProductRepository products;
    private final CatalogSearch search;

    public CatalogService(NamedParameterJdbcTemplate jdbc, ProductRepository products, CatalogSearch search) {
        this.jdbc = jdbc;
        this.products = products;
        this.search = search;
    }

    public List<Map<String, Object>> categories() {
        return Rows.normalize(jdbc.queryForList("""
                SELECT c.id, c.name, COUNT(p.id) FILTER (WHERE p.is_active) AS product_count
                FROM category c LEFT JOIN product p ON p.category_id = c.id
                GROUP BY c.id ORDER BY c.name
                """, Map.of()));
    }

    public Map<String, Object> filters() {
        return search.filterValues(products.findActive());
    }

    public PageResult<Map<String, Object>> search(ProductCriteria criteria, String sort, int page, int pageSize) {
        PageResult<Product> result = search.search(products.findActive(), criteria, ProductSort.fromCode(sort),
                page, pageSize);
        return new PageResult<>(result.items().stream().map(CatalogService::summary).toList(),
                result.total(), result.page(), result.pageSize());
    }

    /** Краткая карточка товара для списка каталога. */
    public static Map<String, Object> summary(Product p) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", p.id());
        row.put("sku", p.sku());
        row.put("name", p.name());
        row.put("category_id", p.categoryId());
        row.put("category", p.category());
        row.put("price", p.price());
        row.put("width_cm", p.widthCm());
        row.put("depth_cm", p.depthCm());
        row.put("height_cm", p.heightCm());
        row.put("material", p.material());
        row.put("color", p.color());
        row.put("image_url", p.imageUrl());
        row.put("available", p.available());
        return row;
    }

    public Map<String, Object> product(long id) {
        Map<String, Object> product = jdbc.queryForList("""
                SELECT p.*, c.name AS category, s.name AS supplier, s.lead_time_days
                FROM product p JOIN category c ON c.id = p.category_id JOIN supplier s ON s.id = p.supplier_id
                WHERE p.id = :id
                """, Map.of("id", id)).stream().findFirst()
                .orElseThrow(() -> new NotFoundException("Товар не найден"));
        Map<String, Object> result = Rows.normalize(product);
        List<Map<String, Object>> stock = Rows.normalize(jdbc.queryForList("""
                SELECT w.id AS warehouse_id, w.name AS warehouse, w.type, s.quantity, s.reserved
                FROM stock s JOIN warehouse w ON w.id = s.warehouse_id
                WHERE s.product_id = :id ORDER BY w.id
                """, Map.of("id", id)));
        result.put("stock", stock);
        result.put("available", stock.stream()
                .mapToInt(s -> ((Number) s.get("quantity")).intValue() - ((Number) s.get("reserved")).intValue())
                .sum());
        return result;
    }

    public List<Map<String, Object>> promotions(boolean activeOnly) {
        List<Map<String, Object>> rows = Rows.normalize(jdbc.queryForList("""
                SELECT pr.id, pr.name, pr.type, pr.category_id, c.name AS category, pr.min_items,
                       pr.discount_percent, pr.starts_at, pr.ends_at
                FROM promotion pr LEFT JOIN category c ON c.id = pr.category_id ORDER BY pr.starts_at
                """, Map.of()));
        if (!activeOnly) {
            return rows;
        }
        LocalDate today = LocalDate.now();
        return rows.stream().filter(r -> !today.isBefore((LocalDate) r.get("starts_at"))
                && !today.isAfter((LocalDate) r.get("ends_at"))).toList();
    }
}
