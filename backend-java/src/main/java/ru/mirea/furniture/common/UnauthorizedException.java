package ru.mirea.furniture.common;

import org.springframework.http.HttpStatus;

/** Нет входа в систему или токен недействителен (401). */
public class UnauthorizedException extends ApiException {

    public UnauthorizedException(String message) {
        super("UNAUTHORIZED", message);
    }

    @Override
    public HttpStatus getStatus() {
        return HttpStatus.UNAUTHORIZED;
    }
}
