package ru.mirea.furniture.repository;

import java.util.Optional;

/** Общий интерфейс хранилища сущностей. */
public interface Repository<T, I> {

    Optional<T> findById(I id);
}
