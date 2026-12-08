package ru.mirea.furniture.pricing;

import java.math.BigDecimal;

/** Скидка: источник (карта лояльности или акция) и сумма. */
public record Discount(String source, BigDecimal amount) {
}
