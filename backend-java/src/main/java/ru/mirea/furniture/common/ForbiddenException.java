package ru.mirea.furniture.common;

import org.springframework.http.HttpStatus;

/** Роли сотрудника недостаточно для действия (403). */
public class ForbiddenException extends ApiException {

    public ForbiddenException(String message) {
        super("FORBIDDEN", message);
    }

    @Override
    public HttpStatus getStatus() {
        return HttpStatus.FORBIDDEN;
    }
}
