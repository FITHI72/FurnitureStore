package ru.mirea.furniture.pricing;

import java.math.BigDecimal;
import java.util.List;

/** Результат расчёта стоимости заказа. discount = null, если скидок нет. */
public record Quote(BigDecimal subtotal, List<Discount> discounts, Discount discount, BigDecimal deliveryCost,
                    BigDecimal assemblyCost, BigDecimal total, BigDecimal prepayment) {

    public BigDecimal discountAmount() {
        return discount == null ? BigDecimal.ZERO : discount.amount();
    }
}
