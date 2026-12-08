package ru.mirea.furniture.pricing;

import java.math.BigDecimal;
import java.util.Optional;
import ru.mirea.furniture.common.Money;

/**
 * Скидка в процентах от некоторой базы (шаблонный метод):
 * наследник определяет, когда правило действует, от какой суммы считать и как назвать скидку.
 */
public abstract class PercentageDiscountRule implements DiscountRule {

    private final BigDecimal percent;

    protected PercentageDiscountRule(BigDecimal percent) {
        this.percent = percent;
    }

    protected abstract boolean isApplicable(PricingContext context);

    protected abstract BigDecimal base(PricingContext context);

    protected abstract String source();

    public BigDecimal getPercent() {
        return percent;
    }

    @Override
    public final Optional<Discount> evaluate(PricingContext context) {
        if (!isApplicable(context)) {
            return Optional.empty();
        }
        BigDecimal amount = Money.percent(base(context), percent);
        return amount.signum() > 0 ? Optional.of(new Discount(source(), amount)) : Optional.empty();
    }
}
