package ru.mirea.furniture.pricing;

import java.util.Optional;

/**
 * Правило скидки (паттерн «Стратегия»). Каждое правило само решает,
 * действует ли оно для заказа, и считает сумму скидки.
 */
public interface DiscountRule {

    Optional<Discount> evaluate(PricingContext context);
}
