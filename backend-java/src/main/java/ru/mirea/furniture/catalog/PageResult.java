package ru.mirea.furniture.catalog;

import java.util.List;

/** Страница результатов. */
public record PageResult<T>(List<T> items, int total, int page, int pageSize) {
}
