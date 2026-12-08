package ru.mirea.furniture.pricing;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import ru.mirea.furniture.common.Money;

/** Данные, по которым правила скидок принимают решение. */
public record PricingContext(List<OrderLine> lines, BigDecimal totalSpent, LocalDate day) {

    public BigDecimal subtotal() {
        return Money.of(lines.stream().map(OrderLine::sum).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    public int itemsCount() {
        return lines.stream().mapToInt(OrderLine::quantity).sum();
    }
}
