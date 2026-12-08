package ru.mirea.furniture.domain;

import java.math.BigDecimal;
import ru.mirea.furniture.delivery.CrewLoad;

/** Бригада доставки и сборки с дневными ограничениями по числу заказов и объёму груза. */
public record Crew(long id, String name, int maxOrdersPerDay, BigDecimal maxVolumeM3) {

    /** Может ли бригада взять ещё один заказ объёмом volume при текущей загрузке. */
    public boolean canTake(CrewLoad load, BigDecimal volume) {
        return load.orders() + 1 <= maxOrdersPerDay && load.volume().add(volume).compareTo(maxVolumeM3) <= 0;
    }
}
