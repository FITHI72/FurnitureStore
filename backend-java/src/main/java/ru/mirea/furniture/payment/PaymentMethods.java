package ru.mirea.furniture.payment;

import java.util.List;
import java.util.Optional;

/** Реестр доступных способов оплаты. */
public final class PaymentMethods {

    private static final List<PaymentMethod> ALL = List.of(new CashPayment(), new CardPayment(),
            new InstallmentPayment());

    private PaymentMethods() {
    }

    public static Optional<PaymentMethod> fromCode(String code) {
        return ALL.stream().filter(m -> m.code().equals(code)).findFirst();
    }

    public static List<PaymentMethod> all() {
        return ALL;
    }
}
