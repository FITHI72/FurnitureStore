package ru.mirea.furniture.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Метод API доступен только авторизованным сотрудникам указанных ролей.
 * Пустой список — любой авторизованный сотрудник.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RequireRoles {

    String[] value() default {};
}
