package ru.mirea.furniture.payment;

/** Способ оплаты «Банковская карта». */
public class CardPayment implements PaymentMethod {

    @Override
    public String code() {
        return "card";
    }

    @Override
    public String title() {
        return "Банковская карта";
    }
}
