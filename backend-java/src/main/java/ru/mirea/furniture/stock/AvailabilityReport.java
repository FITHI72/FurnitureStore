package ru.mirea.furniture.stock;

import java.util.List;

/** Наличие всех позиций заказа. */
public record AvailabilityReport(boolean allAvailable, List<ItemAvailability> items) {
}
