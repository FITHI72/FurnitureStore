package ru.mirea.furniture.domain;

import java.math.BigDecimal;

/** Уровень карты лояльности: начиная с суммы покупок minTotal даёт скидку discountPercent. */
public record LoyaltyLevel(long id, String name, BigDecimal minTotal, BigDecimal discountPercent) {
}
