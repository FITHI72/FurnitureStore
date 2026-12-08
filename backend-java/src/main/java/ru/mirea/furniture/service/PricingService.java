package ru.mirea.furniture.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import ru.mirea.furniture.common.NotFoundException;
import ru.mirea.furniture.common.ValidationException;
import ru.mirea.furniture.domain.DeliveryZone;
import ru.mirea.furniture.domain.LoyaltyLevel;
import ru.mirea.furniture.domain.LoyaltyProgram;
import ru.mirea.furniture.pricing.AssemblyPolicy;
import ru.mirea.furniture.pricing.CategoryPromotionRule;
import ru.mirea.furniture.pricing.DiscountRule;
import ru.mirea.furniture.pricing.LoyaltyDiscountRule;
import ru.mirea.furniture.pricing.OrderLine;
import ru.mirea.furniture.pricing.PriceCalculator;
import ru.mirea.furniture.pricing.PricingContext;
import ru.mirea.furniture.pricing.Quote;
import ru.mirea.furniture.pricing.SetPromotionRule;
import ru.mirea.furniture.repository.CustomerRepository;
import ru.mirea.furniture.web.DeliveryRequest;

/** Загружает правила скидок и тарифы из БД и считает стоимость заказа. */
@Service
public class PricingService {

    private final NamedParameterJdbcTemplate jdbc;
    private final CustomerRepository customers;

    public PricingService(NamedParameterJdbcTemplate jdbc, CustomerRepository customers) {
        this.jdbc = jdbc;
        this.customers = customers;
    }

    public LoyaltyProgram loyaltyProgram() {
        return new LoyaltyProgram(jdbc.query(
                "SELECT id, name, min_total, discount_percent FROM loyalty_level ORDER BY min_total",
                (rs, row) -> new LoyaltyLevel(rs.getLong("id"), rs.getString("name"), rs.getBigDecimal("min_total"),
                        rs.getBigDecimal("discount_percent"))));
    }

    /** Правила скидок: карта лояльности, затем акции в порядке их номеров. */
    public List<DiscountRule> discountRules() {
        List<DiscountRule> rules = new ArrayList<>();
        rules.add(new LoyaltyDiscountRule(loyaltyProgram()));
        rules.addAll(jdbc.query("""
                SELECT id, name, type, category_id, min_items, discount_percent, starts_at, ends_at
                FROM promotion ORDER BY id
                """, (rs, row) -> {
                String name = rs.getString("name");
                BigDecimal percent = rs.getBigDecimal("discount_percent");
                LocalDate from = rs.getDate("starts_at").toLocalDate();
                LocalDate to = rs.getDate("ends_at").toLocalDate();
                return "category".equals(rs.getString("type"))
                        ? new CategoryPromotionRule(name, percent, from, to, rs.getLong("category_id"))
                        : new SetPromotionRule(name, percent, from, to, rs.getInt("min_items"));
            }));
        return rules;
    }

    public DeliveryZone zone(long zoneId) {
        return jdbc.query("SELECT id, name, base_cost, floor_cost FROM delivery_zone WHERE id = :id",
                Map.of("id", zoneId), (rs, row) -> new DeliveryZone(rs.getLong("id"), rs.getString("name"),
                        rs.getBigDecimal("base_cost"), rs.getBigDecimal("floor_cost")))
                .stream().findFirst()
                .orElseThrow(() -> new ValidationException("Зона доставки не найдена"));
    }

    public Quote quote(List<OrderLine> lines, Long customerId, DeliveryRequest delivery, boolean withAssembly) {
        BigDecimal spent = BigDecimal.ZERO;
        if (customerId != null) {
            spent = customers.findById(customerId)
                    .orElseThrow(() -> new NotFoundException("Покупатель не найден")).getTotalSpent();
        }
        DeliveryZone zone = delivery == null ? null : zone(delivery.zoneId());
        PriceCalculator calculator = new PriceCalculator(discountRules(), AssemblyPolicy.STANDARD);
        PricingContext context = new PricingContext(lines, spent, LocalDate.now());
        return calculator.calculate(context, zone,
                delivery == null ? 1 : delivery.floorOrDefault(),
                delivery == null || delivery.elevatorOrDefault(),
                withAssembly);
    }
}
