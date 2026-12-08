package ru.mirea.furniture.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.mirea.furniture.common.ValidationException;
import ru.mirea.furniture.domain.Product;

/** Реализация хранилища товаров на JDBC (Spring NamedParameterJdbcTemplate). */
@Repository
public class JdbcProductRepository implements ProductRepository {

    private static final String SELECT = """
            SELECT p.id, p.sku, p.name, p.category_id, c.name AS category, p.price,
                   p.width_cm, p.depth_cm, p.height_cm, p.material, p.color, p.image_url, p.needs_assembly,
                   p.supplier_id, s.name AS supplier, s.lead_time_days,
                   COALESCE((SELECT SUM(st.quantity - st.reserved) FROM stock st WHERE st.product_id = p.id), 0)
                       AS available,
                   COALESCE((SELECT SUM(oi.quantity) FROM order_item oi JOIN orders o ON o.id = oi.order_id
                             WHERE oi.product_id = p.id AND o.status <> 'cancelled'), 0) AS sold
            FROM product p
            JOIN category c ON c.id = p.category_id
            JOIN supplier s ON s.id = p.supplier_id
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcProductRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Product> findById(Long id) {
        return jdbc.query(SELECT + " WHERE p.id = :id", Map.of("id", id), JdbcProductRepository::map)
                .stream().findFirst();
    }

    @Override
    public List<Product> findActive() {
        return jdbc.query(SELECT + " WHERE p.is_active", JdbcProductRepository::map);
    }

    @Override
    public Map<Long, Product> findByIds(Collection<Long> ids) {
        Map<Long, Product> found = new LinkedHashMap<>();
        if (!ids.isEmpty()) {
            jdbc.query(SELECT + " WHERE p.id IN (:ids) AND p.is_active", Map.of("ids", ids),
                    JdbcProductRepository::map).forEach(p -> found.put(p.id(), p));
        }
        List<Long> missing = ids.stream().filter(id -> !found.containsKey(id)).toList();
        if (!missing.isEmpty()) {
            throw new ValidationException("Товары не найдены: "
                    + missing.stream().map(String::valueOf).collect(Collectors.joining(", ")));
        }
        return found;
    }

    private static Product map(ResultSet rs, int row) throws SQLException {
        return new Product(rs.getLong("id"), rs.getString("sku"), rs.getString("name"), rs.getLong("category_id"),
                rs.getString("category"), rs.getBigDecimal("price"), rs.getInt("width_cm"), rs.getInt("depth_cm"),
                rs.getInt("height_cm"), rs.getString("material"), rs.getString("color"), rs.getString("image_url"),
                rs.getBoolean("needs_assembly"), rs.getLong("supplier_id"), rs.getString("supplier"),
                rs.getInt("lead_time_days"), rs.getInt("available"), rs.getInt("sold"));
    }
}
