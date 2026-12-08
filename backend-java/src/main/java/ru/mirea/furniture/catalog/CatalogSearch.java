package ru.mirea.furniture.catalog;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import org.springframework.stereotype.Component;
import ru.mirea.furniture.domain.Product;

/** Конвейер каталога: фильтр O(n) → сортировка O(n log n) → страница. */
@Component
public class CatalogSearch {

    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;

    public PageResult<Product> search(List<Product> products, ProductCriteria criteria, ProductSort sort,
                                      int page, int pageSize) {
        int safePage = Math.max(1, page);
        int size = Math.min(Math.max(1, pageSize), MAX_PAGE_SIZE);
        List<Product> found = products.stream().filter(criteria::matches).sorted(sort.comparator()).toList();
        int from = Math.min((safePage - 1) * size, found.size());
        int to = Math.min(from + size, found.size());
        return new PageResult<>(found.subList(from, to), found.size(), safePage, size);
    }

    /** Значения для выпадающих списков фильтров. */
    public Map<String, Object> filterValues(List<Product> products) {
        TreeSet<String> materials = new TreeSet<>();
        TreeSet<String> colors = new TreeSet<>();
        for (Product p : products) {
            if (p.material() != null) {
                materials.add(p.material());
            }
            if (p.color() != null) {
                colors.add(p.color());
            }
        }
        BigDecimal min = products.stream().map(Product::price).filter(Objects::nonNull)
                .min(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        BigDecimal max = products.stream().map(Product::price).filter(Objects::nonNull)
                .max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        return Map.of("materials", List.copyOf(materials), "colors", List.copyOf(colors),
                "price_range", Map.of("min", min, "max", max));
    }
}
