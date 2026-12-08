package ru.mirea.furniture.delivery;

import java.time.LocalDate;

/** Ключ загрузки: дата и бригада. */
public record LoadKey(LocalDate date, long crewId) {
}
