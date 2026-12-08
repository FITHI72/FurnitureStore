package ru.mirea.furniture.pricing;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Акция салона: действует только в свой период. */
public abstract class PromotionDiscountRule extends PercentageDiscountRule {

    private final String name;
    private final LocalDate startsAt;
    private final LocalDate endsAt;

    protected PromotionDiscountRule(String name, BigDecimal percent, LocalDate startsAt, LocalDate endsAt) {
        super(percent);
        this.name = name;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
    }

    /** Дополнительное условие конкретного вида акции. */
    protected abstract boolean conditionMet(PricingContext context);

    @Override
    protected final boolean isApplicable(PricingContext context) {
        LocalDate day = context.day();
        return !day.isBefore(startsAt) && !day.isAfter(endsAt) && conditionMet(context);
    }

    @Override
    protected String source() {
        return "Акция «" + name + "»";
    }
}
