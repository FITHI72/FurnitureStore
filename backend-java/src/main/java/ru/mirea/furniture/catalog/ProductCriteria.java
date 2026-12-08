package ru.mirea.furniture.catalog;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import ru.mirea.furniture.domain.Product;

/**
 * Набор фильтров каталога. Каждый заданный параметр добавляет условие-предикат;
 * товар подходит, если выполнены все условия.
 */
public class ProductCriteria {

    private final List<Predicate<Product>> conditions = new ArrayList<>();

    public ProductCriteria text(String query) {
        if (query != null && !query.isBlank()) {
            String q = query.trim();
            conditions.add(p -> p.matchesText(q));
        }
        return this;
    }

    public ProductCriteria category(Long categoryId) {
        if (categoryId != null) {
            conditions.add(p -> p.categoryId() == categoryId);
        }
        return this;
    }

    public ProductCriteria priceBetween(BigDecimal min, BigDecimal max) {
        if (min != null) {
            conditions.add(p -> p.price().compareTo(min) >= 0);
        }
        if (max != null) {
            conditions.add(p -> p.price().compareTo(max) <= 0);
        }
        return this;
    }

    public ProductCriteria fitsInto(Integer maxWidth, Integer maxDepth, Integer maxHeight) {
        if (maxWidth != null || maxDepth != null || maxHeight != null) {
            conditions.add(p -> p.fitsInto(maxWidth, maxDepth, maxHeight));
        }
        return this;
    }

    public ProductCriteria material(String material) {
        if (material != null && !material.isEmpty()) {
            conditions.add(p -> material.equals(p.material()));
        }
        return this;
    }

    public ProductCriteria color(String color) {
        if (color != null && !color.isEmpty()) {
            conditions.add(p -> color.equals(p.color()));
        }
        return this;
    }

    public ProductCriteria inStockOnly(boolean inStock) {
        if (inStock) {
            conditions.add(p -> p.available() > 0);
        }
        return this;
    }

    public boolean matches(Product product) {
        return conditions.stream().allMatch(condition -> condition.test(product));
    }
}
