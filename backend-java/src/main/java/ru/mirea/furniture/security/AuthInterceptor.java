package ru.mirea.furniture.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Arrays;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import ru.mirea.furniture.common.ForbiddenException;
import ru.mirea.furniture.common.UnauthorizedException;

/** Проверяет токен и роль перед вызовом метода, помеченного {@link RequireRoles}. */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    private static final String BEARER = "Bearer ";

    private final JwtService jwtService;

    public AuthInterceptor(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod method)) {
            return true;
        }
        RequireRoles rule = method.getMethodAnnotation(RequireRoles.class);
        if (rule == null) {
            return true;                                       // публичный метод (вход в систему)
        }
        String header = request.getHeader("Authorization");
        CurrentUser user = header != null && header.startsWith(BEARER)
                ? jwtService.parse(header.substring(BEARER.length())).orElse(null)
                : null;
        if (user == null) {
            throw new UnauthorizedException("Требуется вход в систему");
        }
        if (rule.value().length > 0 && Arrays.stream(rule.value()).noneMatch(user.role()::equals)) {
            throw new ForbiddenException("Недостаточно прав для этого действия");
        }
        request.setAttribute(CurrentUser.ATTRIBUTE, user);
        return true;
    }
}
