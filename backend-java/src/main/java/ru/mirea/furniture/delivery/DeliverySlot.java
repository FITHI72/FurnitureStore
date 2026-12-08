package ru.mirea.furniture.delivery;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Свободная пара «дата — бригада» и оставшийся запас бригады в этот день. */
public record DeliverySlot(LocalDate date, long crewId, String crew, int ordersLeft, BigDecimal volumeLeft) {
}
