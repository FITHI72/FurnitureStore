package ru.mirea.furniture.reports;

import java.math.BigDecimal;

/** Продажи одного товара за период. */
public record ProductSales(long productId, String sku, String name, int quantity, BigDecimal revenue) {
}
