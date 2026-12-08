package ru.mirea.furniture.service;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.mirea.furniture.common.Money;
import ru.mirea.furniture.common.NotFoundException;
import ru.mirea.furniture.common.Rows;
import ru.mirea.furniture.common.ValidationException;
import ru.mirea.furniture.domain.Customer;
import ru.mirea.furniture.domain.LoyaltyLevel;
import ru.mirea.furniture.domain.LoyaltyProgram;
import ru.mirea.furniture.repository.CustomerRepository;
import ru.mirea.furniture.web.Requests;

/** Покупатели и их карта лояльности. */
@Service
public class CustomerService {

    private final CustomerRepository customers;
    private final PricingService pricing;
    private final NamedParameterJdbcTemplate jdbc;

    public CustomerService(CustomerRepository customers, PricingService pricing, NamedParameterJdbcTemplate jdbc) {
        this.customers = customers;
        this.pricing = pricing;
        this.jdbc = jdbc;
    }

    public List<Map<String, Object>> search(String phone, String name) {
        return customers.search(Requests.digits(phone), name == null ? "" : name.trim());
    }

    @Transactional
    public Map<String, Object> create(String fullName, String phone, String email) {
        String name = Requests.text(fullName, "full_name", 150);
        String tel = Requests.text(phone, "phone", 20);
        if (Requests.digits(tel).length() < 10) {
            throw new ValidationException("Телефон должен содержать не меньше 10 цифр");
        }
        String mail = email == null || email.isBlank() ? null : email.trim();
        return card(customers.create(name, tel, mail));
    }

    public Map<String, Object> card(long id) {
        Customer customer = customers.findById(id).orElseThrow(() -> new NotFoundException("Покупатель не найден"));
        LoyaltyProgram program = pricing.loyaltyProgram();
        BigDecimal spent = customer.getTotalSpent();
        LoyaltyLevel current = program.currentLevel(spent).orElse(null);
        LoyaltyLevel next = program.nextLevel(spent).orElse(null);

        Map<String, Object> loyalty = new LinkedHashMap<>();
        loyalty.put("level", current == null ? null : current.name());
        loyalty.put("discount_percent", current == null ? BigDecimal.ZERO : current.discountPercent());
        loyalty.put("next_level", next == null ? null : next.name());
        loyalty.put("to_next_level", next == null ? null : Money.of(next.minTotal().subtract(spent)));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", customer.getId());
        result.put("full_name", customer.getFullName());
        result.put("phone", customer.getPhone());
        result.put("email", customer.getEmail());
        result.put("total_spent", spent);
        result.put("created_at", customer.getCreatedAt());
        result.put("loyalty", loyalty);
        result.put("orders", Rows.normalize(jdbc.queryForList("""
                SELECT id, number, created_at, status, total FROM orders
                WHERE customer_id = :id ORDER BY created_at DESC
                """, Map.of("id", id))));
        return result;
    }
}
