package ru.mirea.furniture;

import java.math.BigDecimal;
import ru.mirea.furniture.domain.Product;

/** Тестовые данные для модульных тестов. */
public final class Fixtures {

    private Fixtures() {
    }

    public static Product product(long id, String name, long price, long category, int width, int depth, int height,
                                  boolean assembly, int available, int sold) {
        return new Product(id, String.format("X-%03d", id), name, category, "Категория " + category,
                BigDecimal.valueOf(price), width, depth, height, "ЛДСП", "Белый", null, assembly, 1,
                "Поставщик", 14, available, sold);
    }

    public static Product product(long id, String name, long price, long category) {
        return product(id, name, price, category, 100, 50, 80, false, 1, 0);
    }
}
