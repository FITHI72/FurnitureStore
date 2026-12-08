package ru.mirea.furniture.reports;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Результат ABC-анализа. */
public record AbcResult(BigDecimal totalRevenue, List<AbcItem> items, Map<String, AbcSummary> summary) {
}
