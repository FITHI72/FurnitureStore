package ru.mirea.furniture.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Покупатель салона. */
public class Customer extends Person {

    private final String phone;
    private final String email;
    private final BigDecimal totalSpent;
    private final LocalDateTime createdAt;

    public Customer(long id, String fullName, String phone, String email, BigDecimal totalSpent,
                    LocalDateTime createdAt) {
        super(id, fullName);
        this.phone = phone;
        this.email = email;
        this.totalSpent = totalSpent;
        this.createdAt = createdAt;
    }

    public String getPhone() {
        return phone;
    }

    public String getEmail() {
        return email;
    }

    public BigDecimal getTotalSpent() {
        return totalSpent;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    @Override
    public String describe() {
        return "Покупатель " + getFullName() + ", " + phone;
    }
}
