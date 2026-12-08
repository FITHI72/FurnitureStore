package ru.mirea.furniture.pricing;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Акция «комплект»: скидка на весь заказ, если в нём не меньше minItems предметов. */
public class SetPromotionRule extends PromotionDiscountRule {

    private final int minItems;

    public SetPromotionRule(String name, BigDecimal percent, LocalDate startsAt, LocalDate endsAt, int minItems) {
        super(name, percent, startsAt, endsAt);
        this.minItems = minItems;
    }

    @Override
    protected boolean conditionMet(PricingContext context) {
        return context.itemsCount() >= minItems;
    }

    @Override
    protected BigDecimal base(PricingContext context) {
        return context.subtotal();
    }
}
