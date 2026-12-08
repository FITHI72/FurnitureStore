package ru.mirea.furniture.domain;

import java.util.Arrays;

/** Роль сотрудника и её код в базе данных и API. */
public enum Role {
    CONSULTANT("consultant", "Консультант"),
    CASHIER("cashier", "Кассир"),
    ADMIN("admin", "Администратор");

    private final String code;
    private final String title;

    Role(String code, String title) {
        this.code = code;
        this.title = title;
    }

    public String code() {
        return code;
    }

    public String title() {
        return title;
    }

    public static Role fromCode(String code) {
        return Arrays.stream(values()).filter(r -> r.code.equals(code)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Неизвестная роль: " + code));
    }
}
