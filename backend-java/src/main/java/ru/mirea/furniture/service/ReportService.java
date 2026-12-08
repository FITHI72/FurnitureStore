package ru.mirea.furniture.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import ru.mirea.furniture.common.ValidationException;
import ru.mirea.furniture.domain.OrderStatus;
import ru.mirea.furniture.reports.AbcAnalyzer;
import ru.mirea.furniture.reports.AbcResult;
import ru.mirea.furniture.reports.CategorySales;
import ru.mirea.furniture.reports.DaySales;
import ru.mirea.furniture.reports.OrderTotal;
import ru.mirea.furniture.reports.ProductSales;
import ru.mirea.furniture.reports.SalesAggregator;
import ru.mirea.furniture.reports.SoldLine;

/** Отчёты для кассира и администратора. */
@Service
public class ReportService {

    private final NamedParameterJdbcTemplate jdbc;
    private final SalesAggregator aggregator;
    private final AbcAnalyzer analyzer;

    public ReportService(NamedParameterJdbcTemplate jdbc, SalesAggregator aggregator, AbcAnalyzer analyzer) {
        this.jdbc = jdbc;
        this.aggregator = aggregator;
        this.analyzer = analyzer;
    }

    /** Период отчёта: по умолчанию последние 30 дней. */
    public static LocalDate[] period(LocalDate from, LocalDate to) {
        LocalDate end = to == null ? LocalDate.now() : to;
        LocalDate start = from == null ? end.minusDays(30) : from;
        if (start.isAfter(end)) {
            throw new ValidationException("date_from позже date_to");
        }
        return new LocalDate[] {start, end};
    }

    private static List<String> revenueStatuses() {
        return OrderStatus.REVENUE.stream().map(OrderStatus::code).toList();
    }

    private List<SoldLine> soldLines(LocalDate from, LocalDate to) {
        return jdbc.query("""
                SELECT oi.product_id, p.sku, p.name, c.name AS category, oi.quantity,
                       oi.quantity * oi.unit_price AS revenue
                FROM order_item oi JOIN orders o ON o.id = oi.order_id
                JOIN product p ON p.id = oi.product_id JOIN category c ON c.id = p.category_id
                WHERE o.status IN (:statuses) AND o.created_at::date BETWEEN :from AND :to
                """, Map.of("statuses", revenueStatuses(), "from", from, "to", to),
                (rs, row) -> new SoldLine(rs.getLong("product_id"), rs.getString("sku"), rs.getString("name"),
                        rs.getString("category"), rs.getInt("quantity"), rs.getBigDecimal("revenue")));
    }

    public Map<String, Object> sales(LocalDate from, LocalDate to, String groupBy) {
        LocalDate[] p = period(from, to);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("date_from", p[0]);
        result.put("date_to", p[1]);
        result.put("group_by", groupBy);
        BigDecimal total;
        if ("category".equals(groupBy)) {
            List<CategorySales> rows = aggregator.byCategory(soldLines(p[0], p[1]));
            total = rows.stream().map(CategorySales::revenue).reduce(BigDecimal.ZERO, BigDecimal::add);
            result.put("rows", rows);
        } else if ("day".equals(groupBy)) {
            List<OrderTotal> orders = jdbc.query("""
                    SELECT created_at::date AS day, total FROM orders
                    WHERE status IN (:statuses) AND created_at::date BETWEEN :from AND :to
                    """, Map.of("statuses", revenueStatuses(), "from", p[0], "to", p[1]),
                    (rs, row) -> new OrderTotal(rs.getDate("day").toLocalDate(), rs.getBigDecimal("total")));
            List<DaySales> rows = aggregator.byDay(orders);
            total = rows.stream().map(DaySales::revenue).reduce(BigDecimal.ZERO, BigDecimal::add);
            result.put("rows", rows);
        } else {
            throw new ValidationException("group_by должен быть day или category");
        }
        result.put("total_revenue", total);
        return result;
    }

    public Map<String, Object> topProducts(LocalDate from, LocalDate to, int limit) {
        LocalDate[] p = period(from, to);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("date_from", p[0]);
        result.put("date_to", p[1]);
        result.put("items", aggregator.top(soldLines(p[0], p[1]), limit));
        return result;
    }

    /** ABC-анализ по всем активным товарам: непроданные получают выручку 0 и класс C. */
    public Map<String, Object> abc(LocalDate from, LocalDate to) {
        LocalDate[] p = period(from, to);
        Map<Long, ProductSales> sold = aggregator.byProduct(soldLines(p[0], p[1])).stream()
                .collect(Collectors.toMap(ProductSales::productId, Function.identity()));
        List<ProductSales> all = jdbc.query("SELECT id, sku, name FROM product WHERE is_active",
                (rs, row) -> {
                    long id = rs.getLong("id");
                    ProductSales s = sold.get(id);
                    return new ProductSales(id, rs.getString("sku"), rs.getString("name"),
                            s == null ? 0 : s.quantity(), s == null ? BigDecimal.ZERO : s.revenue());
                });
        AbcResult abc = analyzer.analyze(all);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("date_from", p[0]);
        result.put("date_to", p[1]);
        result.put("total_revenue", abc.totalRevenue());
        result.put("items", abc.items());
        result.put("summary", abc.summary());
        return result;
    }
}
