package ru.mirea.furniture.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ru.mirea.furniture.payment.PaymentKind;
import ru.mirea.furniture.payment.PaymentMethod;
import ru.mirea.furniture.payment.PaymentMethods;

class OrderRulesTest {

    private static final BigDecimal TOTAL = BigDecimal.valueOf(1000);

    @Test
    void paymentAmounts() {
        assertThat(PaymentKind.FULL.amount(TOTAL, BigDecimal.ZERO)).isEqualByComparingTo("1000.00");
        assertThat(PaymentKind.PREPAYMENT.amount(new BigDecimal("1001"), BigDecimal.ZERO))
                .isEqualByComparingTo("500.50");
        assertThat(PaymentKind.BALANCE.amount(TOTAL, BigDecimal.valueOf(400))).isEqualByComparingTo("600.00");
    }

    @ParameterizedTest
    @CsvSource({"full, reserved, true", "prepayment, reserved, true", "full, paid, false",
        "balance, partially_paid, true", "balance, shipped, true", "balance, reserved, false"})
    void paymentKindAllowedByStatus(String kind, String status, boolean allowed) {
        assertThat(PaymentKind.fromCode(kind).orElseThrow().isAllowedFor(OrderStatus.fromCode(status)))
                .isEqualTo(allowed);
    }

    @Test
    void paymentMethodsPolymorphism() {
        PaymentMethod installment = PaymentMethods.fromCode("installment").orElseThrow();
        assertThat(installment.supports(PaymentKind.FULL)).isTrue();
        assertThat(installment.supports(PaymentKind.PREPAYMENT)).isFalse();
        assertThat(PaymentMethods.fromCode("card").orElseThrow().supports(PaymentKind.PREPAYMENT)).isTrue();
        assertThat(PaymentMethods.fromCode("bitcoin")).isEmpty();
        assertThat(PaymentMethods.all()).extracting(PaymentMethod::title).contains("Наличные");
        assertThat(PaymentKind.fromCode("gift")).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"reserved, 1000, false, paid", "reserved, 500, false, partially_paid",
        "reserved, 500, true, awaiting_supply", "shipped, 1000, false, shipped"})
    void statusAfterPayment(String from, long paid, boolean missing, String expected) {
        assertThat(OrderStatus.fromCode(from).afterPayment(TOTAL, BigDecimal.valueOf(paid), missing).code())
                .isEqualTo(expected);
    }

    @Test
    void transitions() {
        assertThat(OrderStatus.afterSupply(TOTAL, TOTAL)).isEqualTo(OrderStatus.PAID);
        assertThat(OrderStatus.afterSupply(TOTAL, BigDecimal.ONE)).isEqualTo(OrderStatus.PARTIALLY_PAID);
        assertThat(OrderStatus.PAID.canShip()).isTrue();
        assertThat(OrderStatus.AWAITING_SUPPLY.canShip()).isFalse();
        assertThat(OrderStatus.SHIPPED.canComplete(TOTAL, TOTAL)).isTrue();
        assertThat(OrderStatus.SHIPPED.canComplete(TOTAL, BigDecimal.ONE)).isFalse();
        assertThat(OrderStatus.RESERVED.canCancel()).isTrue();
        assertThat(OrderStatus.SHIPPED.canCancel()).isFalse();
    }

    @Test
    void personHierarchy() {
        Person customer = new Customer(1, "Иванов Иван", "+7 900 000-00-00", null, BigDecimal.ZERO, null);
        Person cashier = new Employee(2, "Петрова Анна", Role.CASHIER, "cashier", "hash");
        assertThat(customer.describe()).startsWith("Покупатель");
        assertThat(cashier.describe()).isEqualTo("Кассир Петрова Анна");
        assertThat(Role.fromCode("admin")).isEqualTo(Role.ADMIN);
        assertThat(PlaceType.fromCode("showroom").priority()).isGreaterThan(PlaceType.WAREHOUSE.priority());
    }
}
