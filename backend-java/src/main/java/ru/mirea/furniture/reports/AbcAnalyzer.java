package ru.mirea.furniture.reports;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import ru.mirea.furniture.common.Money;

/**
 * ABC-анализ ассортимента по выручке — O(n log n).
 * A — товары, дающие первые 80 % выручки, B — следующие 15 %, C — остальные.
 */
@Component
public class AbcAnalyzer {

    private static final BigDecimal LIMIT_A = BigDecimal.valueOf(80);
    private static final BigDecimal LIMIT_B = BigDecimal.valueOf(95);

    /** Класс определяется долей, накопленной ДО товара: товар, пересекающий 80 %, ещё в классе A. */
    public static String classify(BigDecimal cumulativeBefore) {
        if (cumulativeBefore.compareTo(LIMIT_A) < 0) {
            return "A";
        }
        return cumulativeBefore.compareTo(LIMIT_B) < 0 ? "B" : "C";
    }

    public AbcResult analyze(List<ProductSales> products) {
        List<ProductSales> rows = products.stream()
                .sorted(Comparator.comparing(ProductSales::revenue).reversed().thenComparing(ProductSales::sku))
                .toList();
        BigDecimal total = rows.stream().map(ProductSales::revenue).reduce(BigDecimal.ZERO, BigDecimal::add);
        Map<String, BigDecimal> revenueByClass = new LinkedHashMap<>();
        Map<String, Integer> countByClass = new LinkedHashMap<>();
        for (String cls : List.of("A", "B", "C")) {
            revenueByClass.put(cls, BigDecimal.ZERO);
            countByClass.put(cls, 0);
        }
        List<AbcItem> items = new ArrayList<>();
        BigDecimal cumulative = BigDecimal.ZERO;
        for (ProductSales row : rows) {
            String cls = classify(Money.share(cumulative, total));
            cumulative = cumulative.add(row.revenue());
            items.add(new AbcItem(row.productId(), row.sku(), row.name(), row.revenue(),
                    Money.share(row.revenue(), total), Money.share(cumulative, total), cls));
            revenueByClass.merge(cls, row.revenue(), BigDecimal::add);
            countByClass.merge(cls, 1, Integer::sum);
        }
        Map<String, AbcSummary> summary = new LinkedHashMap<>();
        revenueByClass.forEach((cls, revenue) ->
                summary.put(cls, new AbcSummary(countByClass.get(cls), Money.share(revenue, total))));
        return new AbcResult(total, items, summary);
    }
}
