package ru.mirea.furniture.domain;

import java.util.Arrays;

/** Тип места хранения и его приоритет при резервировании (меньше — раньше). */
public enum PlaceType {
    WAREHOUSE("warehouse", 0),
    SHOWROOM("showroom", 1);

    private final String code;
    private final int priority;

    PlaceType(String code, int priority) {
        this.code = code;
        this.priority = priority;
    }

    public String code() {
        return code;
    }

    public int priority() {
        return priority;
    }

    public static PlaceType fromCode(String code) {
        return Arrays.stream(values()).filter(t -> t.code.equals(code)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Неизвестный тип места хранения: " + code));
    }
}
