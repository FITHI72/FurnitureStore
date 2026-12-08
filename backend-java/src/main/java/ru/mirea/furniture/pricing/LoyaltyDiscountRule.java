package ru.mirea.furniture.pricing;

import java.util.Optional;
import ru.mirea.furniture.common.Money;
import ru.mirea.furniture.domain.LoyaltyProgram;

/** Скидка по карте лояльности: процент зависит от уровня покупателя. */
public class LoyaltyDiscountRule implements DiscountRule {

    public static final String SOURCE = "Карта лояльности";

    private final LoyaltyProgram program;

    public LoyaltyDiscountRule(LoyaltyProgram program) {
        this.program = program;
    }

    @Override
    public Optional<Discount> evaluate(PricingContext context) {
        return program.currentLevel(context.totalSpent())
                .filter(level -> level.discountPercent().signum() > 0)
                .map(level -> new Discount(SOURCE, Money.percent(context.subtotal(), level.discountPercent())))
                .filter(discount -> discount.amount().signum() > 0);
    }
}
