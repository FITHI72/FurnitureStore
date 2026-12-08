package ru.mirea.furniture.common;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Денежные суммы: BigDecimal с двумя знаками, округление «половина — вверх». */
public final class Money {

    public static final BigDecimal ZERO = of(0);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private Money() {
    }

    public static BigDecimal of(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal of(long value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }

    /** Процент от суммы: percent(1000, 5) = 50.00. */
    public static BigDecimal percent(BigDecimal base, BigDecimal percent) {
        return of(base.multiply(percent).divide(HUNDRED));
    }

    /** Доля part от whole в процентах с двумя знаками; при whole = 0 — 0.00. */
    public static BigDecimal share(BigDecimal part, BigDecimal whole) {
        if (whole.signum() == 0) {
            return ZERO;
        }
        return part.multiply(HUNDRED).divide(whole, 2, RoundingMode.HALF_UP);
    }
}
