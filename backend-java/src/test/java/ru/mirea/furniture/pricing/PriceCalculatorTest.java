package ru.mirea.furniture.pricing;

import static org.assertj.core.api.Assertions.assertThat;
import static ru.mirea.furniture.Fixtures.product;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ru.mirea.furniture.common.Money;
import ru.mirea.furniture.domain.DeliveryZone;
import ru.mirea.furniture.domain.LoyaltyLevel;
import ru.mirea.furniture.domain.LoyaltyProgram;

class PriceCalculatorTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 10);
    private static final LoyaltyProgram PROGRAM = new LoyaltyProgram(List.of(
            new LoyaltyLevel(1, "Базовый", BigDecimal.ZERO, BigDecimal.ZERO),
            new LoyaltyLevel(2, "Серебряный", BigDecimal.valueOf(100000), BigDecimal.valueOf(3)),
            new LoyaltyLevel(3, "Золотой", BigDecimal.valueOf(300000), BigDecimal.valueOf(5))));
    private static final List<DiscountRule> RULES = List.of(
            new LoyaltyDiscountRule(PROGRAM),
            new CategoryPromotionRule("Неделя диванов", BigDecimal.TEN, LocalDate.of(2026, 12, 1),
                    LocalDate.of(2026, 12, 31), 1),
            new SetPromotionRule("Комплект", BigDecimal.valueOf(5), LocalDate.of(2026, 11, 1),
                    LocalDate.of(2027, 1, 31), 3),
            new CategoryPromotionRule("Прошедшая", BigDecimal.valueOf(50), LocalDate.of(2026, 10, 1),
                    LocalDate.of(2026, 10, 31), 2));
    private static final OrderLine SOFA = new OrderLine(product(2, "Диван", 54990, 1), 1);
    private static final OrderLine DRESSER = new OrderLine(
            product(25, "Комод", 14990, 6, 80, 45, 95, true, 1, 0), 1);
    private static final OrderLine CHAIRS = new OrderLine(product(33, "Стул", 4990, 8, 47, 53, 82, true, 1, 0), 4);
    private static final DeliveryZone ZONE = new DeliveryZone(2, "До 10 км", BigDecimal.valueOf(2500),
            BigDecimal.valueOf(300));

    private final PriceCalculator calculator = new PriceCalculator(RULES, AssemblyPolicy.STANDARD);

    private static PricingContext context(BigDecimal spent, OrderLine... lines) {
        return new PricingContext(List.of(lines), spent, DAY);
    }

    @Test
    void moneyRoundsHalfUp() {
        assertThat(Money.of(new BigDecimal("10.005"))).isEqualByComparingTo("10.01");
    }

    @Test
    void loyaltyLevels() {
        assertThat(PROGRAM.currentLevel(BigDecimal.valueOf(150000)).orElseThrow().name()).isEqualTo("Серебряный");
        assertThat(PROGRAM.nextLevel(BigDecimal.valueOf(150000)).orElseThrow().name()).isEqualTo("Золотой");
        assertThat(PROGRAM.nextLevel(BigDecimal.valueOf(500000))).isEmpty();
    }

    @Test
    void categoryPromotionAppliesOnlyToItsCategory() {
        assertThat(calculator.candidates(context(BigDecimal.ZERO, SOFA, DRESSER)))
                .containsExactly(new Discount("Акция «Неделя диванов»", new BigDecimal("5499.00")));
    }

    @Test
    void expiredPromotionIsIgnored() {
        OrderLine line = new OrderLine(product(5, "Шкаф", 14990, 2), 1);
        assertThat(calculator.candidates(context(BigDecimal.ZERO, line))).isEmpty();
    }

    @Test
    void setPromotionNeedsMinimumItems() {
        assertThat(calculator.candidates(context(BigDecimal.ZERO, DRESSER, CHAIRS)))
                .contains(new Discount("Акция «Комплект»", new BigDecimal("1747.50")));
    }

    @Test
    void bestDiscountIsMaximumNotSum() {
        List<Discount> all = calculator.candidates(context(BigDecimal.valueOf(400000), SOFA, DRESSER, CHAIRS));
        assertThat(all).hasSize(3);
        BigDecimal max = all.stream().map(Discount::amount).max(BigDecimal::compareTo).orElseThrow();
        assertThat(PriceCalculator.best(all).orElseThrow().amount()).isEqualByComparingTo(max);
    }

    @Test
    void tieKeepsFirstDiscount() {
        List<Discount> tie = List.of(new Discount("a", BigDecimal.ONE), new Discount("b", BigDecimal.ONE));
        assertThat(PriceCalculator.best(tie).orElseThrow().source()).isEqualTo("a");
        assertThat(PriceCalculator.best(List.of())).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"5, false, 3700.00", "5, true, 2500.00", "1, false, 2500.00"})
    void deliveryCost(int floor, boolean elevator, String expected) {
        assertThat(ZONE.cost(floor, elevator)).isEqualByComparingTo(expected);
    }

    @Test
    void assemblyCostPercentAndMinimum() {
        assertThat(AssemblyPolicy.STANDARD.cost(List.of(DRESSER))).isEqualByComparingTo("1499.00");
        OrderLine cheap = new OrderLine(product(7, "Полка", 3000, 9, 10, 10, 10, true, 1, 0), 1);
        assertThat(AssemblyPolicy.STANDARD.cost(List.of(cheap))).isEqualByComparingTo("1000.00");
        assertThat(AssemblyPolicy.STANDARD.cost(List.of(SOFA))).isEqualByComparingTo("0");
    }

    @Test
    void quoteMatchesApiExample() {
        Quote quote = calculator.calculate(context(BigDecimal.ZERO, SOFA, DRESSER), ZONE, 5, false, true);
        assertThat(quote.subtotal()).isEqualByComparingTo("69980.00");
        assertThat(quote.total()).isEqualByComparingTo("69680.00");
        assertThat(quote.prepayment()).isEqualByComparingTo("34840.00");
    }

    @Test
    void totalFormulaWithoutDelivery() {
        Quote q = calculator.calculate(context(BigDecimal.valueOf(120000), SOFA, CHAIRS), null, 1, true, false);
        assertThat(q.total()).isEqualByComparingTo(q.subtotal().subtract(q.discountAmount()));
        assertThat(q.deliveryCost()).isEqualByComparingTo("0");
    }
}
