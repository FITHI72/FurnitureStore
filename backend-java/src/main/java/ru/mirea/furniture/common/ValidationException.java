package ru.mirea.furniture.common;

import org.springframework.http.HttpStatus;

/** Неверные данные запроса (400). */
public class ValidationException extends ApiException {

    public ValidationException(String message) {
        super("VALIDATION_ERROR", message);
    }

    @Override
    public HttpStatus getStatus() {
        return HttpStatus.BAD_REQUEST;
    }
}
