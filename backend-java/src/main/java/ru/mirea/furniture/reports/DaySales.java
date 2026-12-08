package ru.mirea.furniture.reports;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Выручка за день. */
public record DaySales(LocalDate date, int orders, BigDecimal revenue) {
}
