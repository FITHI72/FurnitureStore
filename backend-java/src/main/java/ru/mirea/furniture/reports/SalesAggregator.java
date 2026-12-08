package ru.mirea.furniture.reports;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.stereotype.Component;

/** Группировка продаж с помощью хеш-таблиц и сортировка результатов — O(n log n). */
@Component
public class SalesAggregator {

    public List<DaySales> byDay(List<OrderTotal> orders) {
        Map<LocalDate, DaySales> groups = new TreeMap<>();
        for (OrderTotal order : orders) {
            groups.merge(order.date(), new DaySales(order.date(), 1, order.total()),
                    (a, b) -> new DaySales(a.date(), a.orders() + 1, a.revenue().add(b.revenue())));
        }
        return new ArrayList<>(groups.values());
    }

    public List<CategorySales> byCategory(List<SoldLine> lines) {
        Map<String, CategorySales> groups = new LinkedHashMap<>();
        for (SoldLine line : lines) {
            groups.merge(line.category(), new CategorySales(line.category(), line.quantity(), line.revenue()),
                    (a, b) -> new CategorySales(a.category(), a.quantity() + b.quantity(),
                            a.revenue().add(b.revenue())));
        }
        return groups.values().stream()
                .sorted(Comparator.comparing(CategorySales::revenue).reversed()
                        .thenComparing(CategorySales::category))
                .toList();
    }

    public List<ProductSales> byProduct(List<SoldLine> lines) {
        Map<Long, ProductSales> groups = new LinkedHashMap<>();
        for (SoldLine line : lines) {
            groups.merge(line.productId(),
                    new ProductSales(line.productId(), line.sku(), line.name(), line.quantity(), line.revenue()),
                    (a, b) -> new ProductSales(a.productId(), a.sku(), a.name(), a.quantity() + b.quantity(),
                            a.revenue().add(b.revenue())));
        }
        return new ArrayList<>(groups.values());
    }

    /** Самые продаваемые товары: по количеству, затем по выручке. */
    public List<ProductSales> top(List<SoldLine> lines, int limit) {
        return byProduct(lines).stream()
                .sorted(Comparator.comparingInt(ProductSales::quantity).reversed()
                        .thenComparing(Comparator.comparing(ProductSales::revenue).reversed())
                        .thenComparing(ProductSales::sku))
                .limit(limit)
                .toList();
    }
}
