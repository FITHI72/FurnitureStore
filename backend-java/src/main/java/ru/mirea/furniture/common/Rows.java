package ru.mirea.furniture.common;

import java.sql.Timestamp;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Приведение строк, полученных из JDBC, к виду для JSON:
 * Timestamp → LocalDateTime (без долей секунды), java.sql.Date → LocalDate.
 */
public final class Rows {

    private Rows() {
    }

    public static Map<String, Object> normalize(Map<String, Object> row) {
        if (row == null) {
            return null;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        row.forEach((key, value) -> result.put(key, convert(value)));
        return result;
    }

    public static List<Map<String, Object>> normalize(List<Map<String, Object>> rows) {
        return rows.stream().map(Rows::normalize).toList();
    }

    private static Object convert(Object value) {
        if (value instanceof Timestamp ts) {
            return ts.toLocalDateTime().truncatedTo(ChronoUnit.SECONDS);
        }
        if (value instanceof java.sql.Date date) {
            return date.toLocalDate();
        }
        return value;
    }
}
