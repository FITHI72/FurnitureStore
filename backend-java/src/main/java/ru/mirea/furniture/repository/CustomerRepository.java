package ru.mirea.furniture.repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import ru.mirea.furniture.domain.Customer;

/** Хранилище покупателей. */
public interface CustomerRepository extends Repository<Customer, Long> {

    List<Map<String, Object>> search(String phoneDigits, String name);

    long create(String fullName, String phone, String email);

    void addSpent(long customerId, BigDecimal amount);
}
