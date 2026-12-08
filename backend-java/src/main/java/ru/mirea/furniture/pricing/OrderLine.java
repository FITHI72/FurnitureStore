package ru.mirea.furniture.pricing;

import java.math.BigDecimal;
import ru.mirea.furniture.domain.Product;

/** Позиция заказа: товар и количество. */
public record OrderLine(Product product, int quantity) {

    public BigDecimal sum() {
        return product.price().multiply(BigDecimal.valueOf(quantity));
    }
}
