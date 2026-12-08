package ru.mirea.furniture.repository;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import ru.mirea.furniture.domain.Product;

/** Хранилище товаров. */
public interface ProductRepository extends Repository<Product, Long> {

    /** Все активные товары каталога со свободным остатком и числом продаж. */
    List<Product> findActive();

    /** Активные товары по идентификаторам; если какого-то нет — ошибка 400. */
    Map<Long, Product> findByIds(Collection<Long> ids);
}
