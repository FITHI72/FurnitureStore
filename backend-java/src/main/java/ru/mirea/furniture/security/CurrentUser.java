package ru.mirea.furniture.security;

/** Сотрудник, выполняющий запрос (из токена). */
public record CurrentUser(long id, String role, String fullName) {

    public static final String ATTRIBUTE = "currentUser";
}
