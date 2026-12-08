package ru.mirea.furniture.reports;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReportsTest {

    private final SalesAggregator aggregator = new SalesAggregator();
    private final AbcAnalyzer analyzer = new AbcAnalyzer();

    private static final List<SoldLine> LINES = List.of(
            new SoldLine(1, "A", "a", "Диваны", 1, BigDecimal.valueOf(800)),
            new SoldLine(2, "B", "b", "Шкафы", 3, BigDecimal.valueOf(150)),
            new SoldLine(1, "A", "a", "Диваны", 1, BigDecimal.ZERO),
            new SoldLine(3, "C", "c", "Стулья", 4, BigDecimal.valueOf(50)));

    @Test
    void salesByDaySortedByDate() {
        List<DaySales> rows = aggregator.byDay(List.of(
                new OrderTotal(LocalDate.of(2026, 12, 2), BigDecimal.TEN),
                new OrderTotal(LocalDate.of(2026, 12, 1), BigDecimal.valueOf(5)),
                new OrderTotal(LocalDate.of(2026, 12, 2), BigDecimal.valueOf(7))));
        assertThat(rows).containsExactly(new DaySales(LocalDate.of(2026, 12, 1), 1, BigDecimal.valueOf(5)),
                new DaySales(LocalDate.of(2026, 12, 2), 2, BigDecimal.valueOf(17)));
    }

    @Test
    void salesByCategorySortedByRevenue() {
        List<CategorySales> rows = aggregator.byCategory(LINES);
        assertThat(rows).extracting(CategorySales::category).containsExactly("Диваны", "Шкафы", "Стулья");
        assertThat(rows.get(0).quantity()).isEqualTo(2);
    }

    @Test
    void topProductsByQuantity() {
        assertThat(aggregator.top(LINES, 2)).extracting(ProductSales::sku).containsExactly("C", "B");
    }

    @Test
    void abcClasses() {
        AbcResult result = analyzer.analyze(List.of(
                new ProductSales(1, "A", "a", 1, BigDecimal.valueOf(800)),
                new ProductSales(2, "B", "b", 1, BigDecimal.valueOf(150)),
                new ProductSales(3, "C", "c", 1, BigDecimal.valueOf(50)),
                new ProductSales(4, "D", "d", 0, BigDecimal.ZERO)));
        assertThat(result.items()).extracting(AbcItem::abcClass).containsExactly("A", "B", "C", "C");
        assertThat(result.items().get(3).cumulativeShare()).isEqualByComparingTo("100");
        assertThat(result.summary().get("A")).isEqualTo(new AbcSummary(1, new BigDecimal("80.00")));
    }

    @Test
    void abcOnEmptyData() {
        AbcResult result = analyzer.analyze(List.of());
        assertThat(result.totalRevenue()).isEqualByComparingTo("0");
        assertThat(result.items()).isEmpty();
    }
}
