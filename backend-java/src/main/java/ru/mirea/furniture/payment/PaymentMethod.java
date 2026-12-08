package ru.mirea.furniture.payment;

/** Способ оплаты. Реализации определяют, какие виды платежей они поддерживают. */
public interface PaymentMethod {

    /** Код способа оплаты в API и базе данных. */
    String code();

    /** Название для чека. */
    String title();

    /** По умолчанию способ оплаты подходит для любого вида платежа. */
    default boolean supports(PaymentKind kind) {
        return true;
    }
}
