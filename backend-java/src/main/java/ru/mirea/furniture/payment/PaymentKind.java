package ru.mirea.furniture.payment;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import ru.mirea.furniture.common.Money;
import ru.mirea.furniture.domain.OrderStatus;

/**
 * Вид платежа. Каждый вид сам считает сумму (полиморфизм через методы констант перечисления)
 * и знает, в каких статусах заказа он допустим.
 */
public enum PaymentKind {
    FULL("full", EnumSet.of(OrderStatus.RESERVED)) {
        @Override
        public BigDecimal amount(BigDecimal total, BigDecimal paid) {
            return Money.of(total);
        }
    },
    PREPAYMENT("prepayment", EnumSet.of(OrderStatus.RESERVED)) {
        @Override
        public BigDecimal amount(BigDecimal total, BigDecimal paid) {
            return Money.percent(total, PREPAYMENT_PERCENT);
        }
    },
    BALANCE("balance", EnumSet.of(OrderStatus.PARTIALLY_PAID, OrderStatus.AWAITING_SUPPLY, OrderStatus.SHIPPED)) {
        @Override
        public BigDecimal amount(BigDecimal total, BigDecimal paid) {
            return Money.of(total.subtract(paid));
        }
    };

    /** Предоплата — 50 % суммы заказа. */
    public static final BigDecimal PREPAYMENT_PERCENT = BigDecimal.valueOf(50);

    private final String code;
    private final Set<OrderStatus> allowedFrom;

    PaymentKind(String code, Set<OrderStatus> allowedFrom) {
        this.code = code;
        this.allowedFrom = allowedFrom;
    }

    /** Сумма платежа считается сервером, а не вводится кассиром. */
    public abstract BigDecimal amount(BigDecimal total, BigDecimal paid);

    public boolean isAllowedFor(OrderStatus status) {
        return allowedFrom.contains(status);
    }

    public String code() {
        return code;
    }

    public static Optional<PaymentKind> fromCode(String code) {
        return Arrays.stream(values()).filter(k -> k.code.equals(code)).findFirst();
    }
}
