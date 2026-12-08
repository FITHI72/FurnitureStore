package ru.mirea.furniture.domain;

/** Остаток товара в одном месте хранения; free = quantity − reserved. */
public record StockPlace(long warehouseId, PlaceType type, int free) {
}
