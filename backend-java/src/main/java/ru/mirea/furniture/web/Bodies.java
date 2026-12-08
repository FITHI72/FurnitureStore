package ru.mirea.furniture.web;

import java.util.List;
import ru.mirea.furniture.stock.ItemRequest;

/** Тела запросов API (поля в JSON — в snake_case). */
public final class Bodies {

    private Bodies() {
    }

    /** Вход: логин и пароль. */
    public record Login(String login, String password) {
    }

    /** Список позиций. */
    public record Items(List<ItemRequest> items) {
    }

    /** Новый покупатель. */
    public record NewCustomer(String fullName, String phone, String email) {
    }

    /** Расчёт стоимости. */
    public record QuoteBody(Long customerId, List<ItemRequest> items, DeliveryRequest delivery, Boolean assembly) {
    }

    /** Оформление заказа. */
    public record OrderBody(String selectionCode, Long customerId, List<ItemRequest> items,
                            DeliveryRequest delivery) {
    }

    /** Оплата. */
    public record Payment(String kind, String method) {
    }

    /** Назначение доставки (дата необязательна). */
    public record Schedule(String date) {
    }
}
