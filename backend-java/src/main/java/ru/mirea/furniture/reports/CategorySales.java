package ru.mirea.furniture.reports;

import java.math.BigDecimal;

/** Продажи по категории. */
public record CategorySales(String category, int quantity, BigDecimal revenue) {
}
