package ru.mirea.furniture.payment;

/** Способ оплаты «Рассрочка». */
public class InstallmentPayment implements PaymentMethod {

    @Override
    public String code() {
        return "installment";
    }

    @Override
    public String title() {
        return "Рассрочка";
    }

    /** Рассрочка оформляется только на всю сумму заказа. */
    @Override
    public boolean supports(PaymentKind kind) {
        return kind == PaymentKind.FULL;
    }
}
