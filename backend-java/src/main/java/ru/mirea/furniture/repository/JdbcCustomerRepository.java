package ru.mirea.furniture.repository;

import java.math.BigDecimal;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.mirea.furniture.common.ConflictException;
import ru.mirea.furniture.common.Rows;
import ru.mirea.furniture.domain.Customer;

/** Реализация хранилища покупателей на JDBC. */
@Repository
public class JdbcCustomerRepository implements CustomerRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcCustomerRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Customer> findById(Long id) {
        return jdbc.query("SELECT id, full_name, phone, email, total_spent, created_at FROM customer WHERE id = :id",
                Map.of("id", id), (rs, row) -> new Customer(rs.getLong("id"), rs.getString("full_name"),
                        rs.getString("phone"), rs.getString("email"), rs.getBigDecimal("total_spent"),
                        rs.getTimestamp("created_at").toLocalDateTime().truncatedTo(ChronoUnit.SECONDS)))
                .stream().findFirst();
    }

    @Override
    public List<Map<String, Object>> search(String phoneDigits, String name) {
        Map<String, Object> params = new HashMap<>();
        params.put("phone", "%" + phoneDigits + "%");
        params.put("name", "%" + name + "%");
        params.put("noPhone", phoneDigits.isEmpty());
        params.put("noName", name.isEmpty());
        return Rows.normalize(jdbc.queryForList("""
                SELECT id, full_name, phone, email, total_spent FROM customer
                WHERE (:noPhone OR regexp_replace(phone, '\\D', '', 'g') LIKE :phone)
                  AND (:noName OR full_name ILIKE :name)
                ORDER BY full_name LIMIT 50
                """, params));
    }

    @Override
    public long create(String fullName, String phone, String email) {
        Map<String, Object> params = new HashMap<>();
        params.put("name", fullName);
        params.put("phone", phone);
        params.put("email", email);
        try {
            Long id = jdbc.queryForObject("""
                    INSERT INTO customer (full_name, phone, email) VALUES (:name, :phone, :email) RETURNING id
                    """, params, Long.class);
            return id == null ? 0 : id;
        } catch (DuplicateKeyException e) {
            throw new ConflictException("CUSTOMER_EXISTS", "Покупатель с таким телефоном уже есть");
        }
    }

    @Override
    public void addSpent(long customerId, BigDecimal amount) {
        jdbc.update("UPDATE customer SET total_spent = total_spent + :amount WHERE id = :id",
                Map.of("amount", amount, "id", customerId));
    }
}
