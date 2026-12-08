package ru.mirea.furniture.security;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import org.springframework.stereotype.Component;

/** Пароли: PBKDF2-HMAC-SHA256, формат pbkdf2_sha256$итерации$соль$хеш (совместим с Python-сервером). */
@Component
public class PasswordHasher {

    public static final int ITERATIONS = 100_000;
    private static final int KEY_BITS = 256;
    private static final String PREFIX = "pbkdf2_sha256";

    public String hash(String password, String salt, int iterations) {
        return PREFIX + "$" + iterations + "$" + salt + "$" + digest(password, salt, iterations);
    }

    public String hash(String password) {
        byte[] salt = new byte[8];
        new SecureRandom().nextBytes(salt);
        return hash(password, HexFormat.of().formatHex(salt), ITERATIONS);
    }

    public boolean verify(String password, String stored) {
        if (stored == null) {
            return false;
        }
        String[] parts = stored.split("\\$");
        if (parts.length != 4 || !PREFIX.equals(parts[0])) {
            return false;
        }
        int iterations;
        try {
            iterations = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            return false;
        }
        byte[] actual = digest(password, parts[2], iterations).getBytes(StandardCharsets.UTF_8);
        byte[] expected = parts[3].getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(actual, expected);       // сравнение без утечки по времени
    }

    private static String digest(String password, String salt, int iterations) {
        try {
            PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt.getBytes(StandardCharsets.UTF_8),
                    iterations, KEY_BITS);
            byte[] key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            return HexFormat.of().formatHex(key);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("PBKDF2 недоступен", e);
        }
    }
}
