package ru.mirea.furniture.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.Optional;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import ru.mirea.furniture.domain.Employee;

/** Токены JWT (HS256). Формат совпадает с Python-сервером: sub, role, name, exp. */
@Component
public class JwtService {

    private final SecretKey key;
    private final long tokenHours;

    public JwtService(@Value("${app.jwt-secret}") String secret, @Value("${app.token-hours}") long tokenHours) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.tokenHours = tokenHours;
    }

    public String create(Employee employee) {
        Instant expires = Instant.now().plus(tokenHours, ChronoUnit.HOURS);
        return Jwts.builder()
                .subject(String.valueOf(employee.getId()))
                .claim("role", employee.getRole().code())
                .claim("name", employee.getFullName())
                .expiration(Date.from(expires))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    public Optional<CurrentUser> parse(String token) {
        try {
            Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
            return Optional.of(new CurrentUser(Long.parseLong(claims.getSubject()),
                    claims.get("role", String.class), claims.get("name", String.class)));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
