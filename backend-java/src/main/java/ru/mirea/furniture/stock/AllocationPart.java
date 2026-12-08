package ru.mirea.furniture.stock;

/** Сколько единиц товара берётся из конкретного места хранения. */
public record AllocationPart(long warehouseId, int quantity) {
}
