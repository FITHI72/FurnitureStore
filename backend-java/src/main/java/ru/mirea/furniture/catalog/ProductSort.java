package ru.mirea.furniture.catalog;

import java.util.Arrays;
import java.util.Comparator;
import ru.mirea.furniture.domain.Product;

/** Режимы сортировки каталога; у каждого свой компаратор. */
public enum ProductSort {
    PRICE_ASC("price_asc", Comparator.comparing(Product::price).thenComparing(Product::name)),
    PRICE_DESC("price_desc", Comparator.comparing(Product::price).thenComparing(Product::name).reversed()),
    NAME("name", Comparator.comparing((Product p) -> p.name().toLowerCase())),
    POPULAR("popular", Comparator.comparingInt((Product p) -> -p.sold())
            .thenComparing((Product p) -> p.name().toLowerCase()));

    private final String code;
    private final Comparator<Product> comparator;

    ProductSort(String code, Comparator<Product> comparator) {
        this.code = code;
        this.comparator = comparator;
    }

    public Comparator<Product> comparator() {
        return comparator;
    }

    public String code() {
        return code;
    }

    /** Неизвестный режим — сортировка по названию. */
    public static ProductSort fromCode(String code) {
        return Arrays.stream(values()).filter(s -> s.code.equals(code)).findFirst().orElse(NAME);
    }
}
