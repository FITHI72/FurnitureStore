package ru.mirea.furniture.payment;

/** Способ оплаты «Наличные». */
public class CashPayment implements PaymentMethod {

    @Override
    public String code() {
        return "cash";
    }

    @Override
    public String title() {
        return "Наличные";
    }
}
