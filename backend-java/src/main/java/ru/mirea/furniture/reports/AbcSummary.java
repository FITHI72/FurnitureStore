package ru.mirea.furniture.reports;

import java.math.BigDecimal;

/** Итог по классу ABC: число товаров и доля выручки. */
public record AbcSummary(int count, BigDecimal share) {
}
