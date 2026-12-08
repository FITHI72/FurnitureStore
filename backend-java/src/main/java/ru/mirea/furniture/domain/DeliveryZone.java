package ru.mirea.furniture.domain;

import java.math.BigDecimal;
import ru.mirea.furniture.common.Money;

/** Зона доставки и её тарифы. */
public record DeliveryZone(long id, String name, BigDecimal baseCost, BigDecimal floorCost) {

    /** Базовый тариф + подъём (этаж − 1) × тариф, если в доме нет лифта. */
    public BigDecimal cost(int floor, boolean hasElevator) {
        BigDecimal floors = BigDecimal.valueOf(Math.max(floor - 1, 0));
        BigDecimal lift = hasElevator ? BigDecimal.ZERO : floorCost.multiply(floors);
        return Money.of(baseCost.add(lift));
    }
}
