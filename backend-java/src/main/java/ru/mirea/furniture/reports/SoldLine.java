package ru.mirea.furniture.reports;

import java.math.BigDecimal;

/** Проданная позиция заказа (по цене на момент покупки). */
public record SoldLine(long productId, String sku, String name, String category, int quantity, BigDecimal revenue) {
}
