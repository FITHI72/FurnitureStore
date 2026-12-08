package ru.mirea.furniture.reports;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Сумма одного заказа и дата его оформления. */
public record OrderTotal(LocalDate date, BigDecimal total) {
}
