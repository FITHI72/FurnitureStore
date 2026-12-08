package ru.mirea.furniture.web;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import ru.mirea.furniture.common.ValidationException;
import ru.mirea.furniture.stock.ItemRequest;

/** Проверка данных из тела запроса. */
public final class Requests {

    private Requests() {
    }

    /** Позиции [{product_id, quantity}]: непустой список, объединённый по товарам. */
    public static List<ItemRequest> items(List<ItemRequest> items) {
        if (items == null || items.isEmpty()) {
            throw new ValidationException("Нужен непустой список позиций «items»");
        }
        for (ItemRequest item : items) {
            if (item == null || item.productId() == null || item.productId() < 1) {
                throw new ValidationException("Поле «product_id» должно быть целым числом не меньше 1");
            }
            if (item.quantity() == null || item.quantity() < 1) {
                throw new ValidationException("Поле «quantity» должно быть целым числом не меньше 1");
            }
        }
        return ItemRequest.merge(items);
    }

    public static String text(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new ValidationException("Поле «" + field + "» обязательно");
        }
        if (value.length() > maxLength) {
            throw new ValidationException("Поле «" + field + "» длиннее " + maxLength + " символов");
        }
        return value.trim();
    }

    public static long positiveId(Long value, String field) {
        if (value == null || value < 1) {
            throw new ValidationException("Поле «" + field + "» должно быть целым числом не меньше 1");
        }
        return value;
    }

    /** Проверка параметров доставки; null — самовывоз. */
    public static DeliveryRequest delivery(DeliveryRequest delivery, boolean withAddress) {
        if (delivery == null) {
            return null;
        }
        positiveId(delivery.zoneId(), "zone_id");
        if (delivery.floor() != null && delivery.floor() < 1) {
            throw new ValidationException("Этаж должен быть целым числом от 1");
        }
        if (withAddress) {
            text(delivery.address(), "address", 250);
        }
        return delivery;
    }

    public static LocalDate date(String value, String field) {
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException | NullPointerException e) {
            throw new ValidationException("«" + field + "» должно быть датой в формате ГГГГ-ММ-ДД");
        }
    }

    public static String digits(String value) {
        return value == null ? "" : value.replaceAll("\\D", "");
    }
}
