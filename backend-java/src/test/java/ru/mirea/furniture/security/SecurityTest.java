package ru.mirea.furniture.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ru.mirea.furniture.domain.Employee;
import ru.mirea.furniture.domain.Role;

class SecurityTest {

    private static final String SECRET = "x".repeat(32);

    private final PasswordHasher hasher = new PasswordHasher();

    @Test
    void passwordRoundTrip() {
        String stored = hasher.hash("1234", "abc", 1000);
        assertThat(hasher.verify("1234", stored)).isTrue();
        assertThat(hasher.verify("4321", stored)).isFalse();
        assertThat(hasher.verify("1234", hasher.hash("1234"))).isTrue();
    }

    @Test
    void compatibleWithSeedData() {
        assertThat(hasher.hash("1234", "frt-salt-cashier1", PasswordHasher.ITERATIONS))
                .startsWith("pbkdf2_sha256$100000$frt-salt-cashier1$");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "garbage", "md5$1$a$b", "pbkdf2_sha256$x$a$b"})
    void badHashIsRejected(String stored) {
        assertThat(hasher.verify("1234", stored)).isFalse();
        assertThat(hasher.verify("1234", null)).isFalse();
    }

    @Test
    void tokenRoundTrip() {
        JwtService jwt = new JwtService(SECRET, 1);
        String token = jwt.create(new Employee(3, "Кассир", Role.CASHIER, "cashier1", "h"));
        assertThat(jwt.parse(token)).contains(new CurrentUser(3, "cashier", "Кассир"));
        assertThat(new JwtService("y".repeat(32), 1).parse(token)).isEmpty();
        assertThat(new JwtService(SECRET, -1).parse(new JwtService(SECRET, -1)
                .create(new Employee(3, "К", Role.CASHIER, "c", "h")))).isEmpty();
        assertThat(jwt.parse("not-a-token")).isEmpty();
    }
}
