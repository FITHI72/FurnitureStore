package ru.mirea.furniture.pricing;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Акция на категорию: скидка только на товары этой категории. */
public class CategoryPromotionRule extends PromotionDiscountRule {

    private final long categoryId;

    public CategoryPromotionRule(String name, BigDecimal percent, LocalDate startsAt, LocalDate endsAt,
                                 long categoryId) {
        super(name, percent, startsAt, endsAt);
        this.categoryId = categoryId;
    }

    @Override
    protected boolean conditionMet(PricingContext context) {
        return true;
    }

    @Override
    protected BigDecimal base(PricingContext context) {
        return context.lines().stream()
                .filter(line -> line.product().categoryId() == categoryId)
                .map(OrderLine::sum)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
