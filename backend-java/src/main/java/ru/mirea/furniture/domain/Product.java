package ru.mirea.furniture.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Товар каталога.
 *
 * @param available свободный остаток во всех местах хранения
 * @param sold      продано штук (для сортировки по популярности)
 */
public record Product(long id, String sku, String name, long categoryId, String category, BigDecimal price,
                      int widthCm, int depthCm, int heightCm, String material, String color, String imageUrl,
                      boolean needsAssembly, long supplierId, String supplier, int leadTimeDays,
                      int available, int sold) {

    private static final BigDecimal CM3_IN_M3 = BigDecimal.valueOf(1_000_000);

    /** Поиск подстроки в названии или артикуле без учёта регистра. */
    public boolean matchesText(String query) {
        String q = query.toLowerCase();
        return name.toLowerCase().contains(q) || sku.toLowerCase().contains(q);
    }

    /** «Впишется ли»: каждый заданный габарит не больше ограничения (null — без ограничения). */
    public boolean fitsInto(Integer maxWidth, Integer maxDepth, Integer maxHeight) {
        return (maxWidth == null || widthCm <= maxWidth)
                && (maxDepth == null || depthCm <= maxDepth)
                && (maxHeight == null || heightCm <= maxHeight);
    }

    /** Объём одной единицы товара в м³. */
    public BigDecimal volumeM3() {
        return BigDecimal.valueOf((long) widthCm * depthCm * heightCm).divide(CM3_IN_M3, 6, RoundingMode.HALF_UP);
    }
}
