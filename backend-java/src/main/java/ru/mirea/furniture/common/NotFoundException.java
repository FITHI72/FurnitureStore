package ru.mirea.furniture.common;

import org.springframework.http.HttpStatus;

/** Объект не найден (404). */
public class NotFoundException extends ApiException {

    public NotFoundException(String message) {
        super("NOT_FOUND", message);
    }

    @Override
    public HttpStatus getStatus() {
        return HttpStatus.NOT_FOUND;
    }
}
