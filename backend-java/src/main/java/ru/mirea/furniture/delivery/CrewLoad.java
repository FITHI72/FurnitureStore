package ru.mirea.furniture.delivery;

import java.math.BigDecimal;

/** Загрузка бригады на день: число заказов и объём груза в м³. */
public record CrewLoad(int orders, BigDecimal volume) {

    public static final CrewLoad EMPTY = new CrewLoad(0, BigDecimal.ZERO);

    public CrewLoad plus(BigDecimal orderVolume) {
        return new CrewLoad(orders + 1, volume.add(orderVolume));
    }
}
