package ru.mirea.furniture.common;

import org.springframework.http.HttpStatus;

/** Действие недопустимо в текущем состоянии объекта (409): INVALID_STATUS, CREW_UNAVAILABLE и т.д. */
public class ConflictException extends ApiException {

    public ConflictException(String code, String message) {
        super(code, message);
    }

    @Override
    public HttpStatus getStatus() {
        return HttpStatus.CONFLICT;
    }
}
