package ru.mirea.furniture.domain;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;

/**
 * Статус заказа и правила переходов:
 * reserved → partially_paid / paid → (awaiting_supply) → shipped → completed; до отгрузки — cancelled.
 */
public enum OrderStatus {
    NEW("new"),
    RESERVED("reserved"),
    PARTIALLY_PAID("partially_paid"),
    PAID("paid"),
    AWAITING_SUPPLY("awaiting_supply"),
    SHIPPED("shipped"),
    COMPLETED("completed"),
    CANCELLED("cancelled");

    /** Заказы, которые учитываются в выручке. */
    public static final Set<OrderStatus> REVENUE =
            EnumSet.of(PARTIALLY_PAID, PAID, AWAITING_SUPPLY, SHIPPED, COMPLETED);
    private static final Set<OrderStatus> CANCELLABLE =
            EnumSet.of(NEW, RESERVED, PARTIALLY_PAID, PAID, AWAITING_SUPPLY);

    private final String code;

    OrderStatus(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }

    public static OrderStatus fromCode(String code) {
        return Arrays.stream(values()).filter(s -> s.code.equals(code)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Неизвестный статус заказа: " + code));
    }

    public boolean canShip() {
        return this == PAID || this == PARTIALLY_PAID;
    }

    public boolean canCancel() {
        return CANCELLABLE.contains(this);
    }

    public boolean canComplete(BigDecimal total, BigDecimal paid) {
        return this == SHIPPED && paid.compareTo(total) >= 0;
    }

    /** Новый статус после приёма оплаты. */
    public OrderStatus afterPayment(BigDecimal total, BigDecimal paid, boolean hasMissingItems) {
        if (this == SHIPPED) {
            return SHIPPED;
        }
        if (hasMissingItems) {
            return AWAITING_SUPPLY;
        }
        return paid.compareTo(total) >= 0 ? PAID : PARTIALLY_PAID;
    }

    /** Статус, когда весь недостающий товар поступил на склад. */
    public static OrderStatus afterSupply(BigDecimal total, BigDecimal paid) {
        return paid.compareTo(total) >= 0 ? PAID : PARTIALLY_PAID;
    }
}
