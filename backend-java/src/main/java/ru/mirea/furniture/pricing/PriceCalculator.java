package ru.mirea.furniture.pricing;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import ru.mirea.furniture.common.Money;
import ru.mirea.furniture.domain.DeliveryZone;
import ru.mirea.furniture.payment.PaymentKind;

/**
 * Калькулятор стоимости заказа. Скидки не суммируются — из всех правил,
 * которые сработали, выбирается наибольшая скидка (O(k · p)).
 */
public class PriceCalculator {

    private final List<DiscountRule> rules;
    private final AssemblyPolicy assemblyPolicy;

    public PriceCalculator(List<DiscountRule> rules, AssemblyPolicy assemblyPolicy) {
        this.rules = List.copyOf(rules);
        this.assemblyPolicy = assemblyPolicy;
    }

    public List<Discount> candidates(PricingContext context) {
        List<Discount> result = new ArrayList<>();
        for (DiscountRule rule : rules) {
            rule.evaluate(context).ifPresent(result::add);
        }
        return result;
    }

    /** Наибольшая скидка; при равенстве — первая найденная. */
    public static Optional<Discount> best(List<Discount> candidates) {
        Discount best = null;
        for (Discount candidate : candidates) {
            if (best == null || candidate.amount().compareTo(best.amount()) > 0) {
                best = candidate;
            }
        }
        return Optional.ofNullable(best);
    }

    /**
     * @param zone зона доставки или null для самовывоза
     */
    public Quote calculate(PricingContext context, DeliveryZone zone, int floor, boolean hasElevator,
                           boolean withAssembly) {
        BigDecimal subtotal = context.subtotal();
        List<Discount> candidates = candidates(context);
        Discount chosen = best(candidates).orElse(null);
        BigDecimal discount = chosen == null ? BigDecimal.ZERO : chosen.amount();
        BigDecimal delivery = zone == null ? Money.ZERO : zone.cost(floor, hasElevator);
        BigDecimal assembly = withAssembly ? assemblyPolicy.cost(context.lines()) : Money.ZERO;
        BigDecimal total = Money.of(subtotal.subtract(discount).add(delivery).add(assembly));
        BigDecimal prepayment = PaymentKind.PREPAYMENT.amount(total, BigDecimal.ZERO);
        return new Quote(subtotal, candidates, chosen, delivery, assembly, total, prepayment);
    }
}
