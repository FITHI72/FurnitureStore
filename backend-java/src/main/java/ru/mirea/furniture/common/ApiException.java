package ru.mirea.furniture.common;

import org.springframework.http.HttpStatus;

/**
 * Базовое исключение API. Каждый наследник задаёт HTTP-статус и код ошибки,
 * а обработчик {@code GlobalExceptionHandler} превращает их в ответ
 * {@code {"error": {"code": ..., "message": ...}}}.
 */
public abstract class ApiException extends RuntimeException {

    private final String code;

    protected ApiException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }

    public abstract HttpStatus getStatus();
}
