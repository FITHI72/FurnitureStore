package ru.mirea.furniture.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.mirea.furniture.common.ConflictException;
import ru.mirea.furniture.common.NotFoundException;
import ru.mirea.furniture.common.Rows;
import ru.mirea.furniture.common.ValidationException;
import ru.mirea.furniture.delivery.CrewLoad;
import ru.mirea.furniture.delivery.DeliveryPlanner;
import ru.mirea.furniture.delivery.DeliverySlot;
import ru.mirea.furniture.delivery.LoadKey;
import ru.mirea.furniture.domain.Crew;
import ru.mirea.furniture.domain.Product;
import ru.mirea.furniture.pricing.OrderLine;
import ru.mirea.furniture.repository.ProductRepository;

/** Доставка: зоны, бригады, подбор даты, график. */
@Service
public class DeliveryService {

    private final NamedParameterJdbcTemplate jdbc;
    private final ProductRepository products;
    private final DeliveryPlanner planner;
    private final OrderService orders;

    public DeliveryService(NamedParameterJdbcTemplate jdbc, ProductRepository products, DeliveryPlanner planner,
                           OrderService orders) {
        this.jdbc = jdbc;
        this.products = products;
        this.planner = planner;
        this.orders = orders;
    }

    public List<Map<String, Object>> zones() {
        return Rows.normalize(jdbc.queryForList(
                "SELECT id, name, base_cost, floor_cost FROM delivery_zone ORDER BY base_cost", Map.of()));
    }

    public List<Crew> crews() {
        return jdbc.query("SELECT id, name, max_orders_per_day, max_volume_m3 FROM crew ORDER BY id",
                (rs, row) -> new Crew(rs.getLong("id"), rs.getString("name"), rs.getInt("max_orders_per_day"),
                        rs.getBigDecimal("max_volume_m3")));
    }

    public static LocalDate earliestDate() {
        return LocalDate.now().plusDays(DeliveryPlanner.MIN_LEAD_DAYS);
    }

    /** Не раньше чем через 2 дня и не раньше следующего дня после ожидаемой поставки недостающего товара. */
    public LocalDate earliestFor(long orderId) {
        LocalDate earliest = earliestDate();
        java.sql.Date supply = jdbc.queryForObject("""
                SELECT MAX(expected_date) FROM supply_request
                WHERE order_id = :id AND status IN ('created', 'sent')
                """, Map.of("id", orderId), java.sql.Date.class);
        if (supply != null && supply.toLocalDate().plusDays(1).isAfter(earliest)) {
            earliest = supply.toLocalDate().plusDays(1);
        }
        return earliest;
    }

    /** Заказ с доставкой, которую ещё можно планировать. */
    private void checkOrder(long orderId) {
        String status = jdbc.queryForList("SELECT status FROM orders WHERE id = :id", Map.of("id", orderId),
                String.class).stream().findFirst().orElseThrow(() -> new NotFoundException("Заказ не найден"));
        if ("cancelled".equals(status) || "completed".equals(status)) {
            throw new ConflictException("INVALID_STATUS", "Заказ отменён или уже выполнен");
        }
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM delivery WHERE order_id = :id",
                Map.of("id", orderId), Integer.class);
        if (count == null || count == 0) {
            throw new ConflictException("INVALID_STATUS", "Заказ оформлен как самовывоз");
        }
    }

    /** Объём груза заказа по габаритам товаров. */
    private BigDecimal orderVolume(long orderId) {
        List<Map<String, Object>> items = jdbc.queryForList(
                "SELECT product_id, quantity FROM order_item WHERE order_id = :id", Map.of("id", orderId));
        Map<Long, Product> found = products.findByIds(items.stream()
                .map(i -> ((Number) i.get("product_id")).longValue()).distinct().toList());
        List<OrderLine> lines = items.stream().map(i -> new OrderLine(
                found.get(((Number) i.get("product_id")).longValue()), ((Number) i.get("quantity")).intValue()))
                .toList();
        return DeliveryPlanner.volumeOf(lines);
    }

    /** Загрузка бригад за период: {(дата, бригада) → (заказов, объём)}. */
    private Map<LoadKey, CrewLoad> loads(LocalDate from, LocalDate to, long excludeOrderId) {
        Map<LoadKey, CrewLoad> result = new HashMap<>();
        jdbc.query("""
                SELECT d.scheduled_date, d.crew_id, d.order_id,
                       SUM(p.width_cm * p.depth_cm * p.height_cm * oi.quantity) / 1000000.0 AS volume
                FROM delivery d
                JOIN order_item oi ON oi.order_id = d.order_id
                JOIN product p ON p.id = oi.product_id
                WHERE d.scheduled_date BETWEEN :from AND :to AND d.crew_id IS NOT NULL
                  AND d.status <> 'cancelled' AND d.order_id <> :exclude
                GROUP BY d.scheduled_date, d.crew_id, d.order_id
                """, Map.of("from", from, "to", to, "exclude", excludeOrderId), rs -> {
                LoadKey key = new LoadKey(rs.getDate("scheduled_date").toLocalDate(), rs.getLong("crew_id"));
                result.merge(key, CrewLoad.EMPTY.plus(rs.getBigDecimal("volume")),
                        (a, b) -> new CrewLoad(a.orders() + b.orders(), a.volume().add(b.volume())));
            });
        return result;
    }

    public Map<String, Object> slots(long orderId, LocalDate from) {
        checkOrder(orderId);
        LocalDate earliest = earliestFor(orderId);
        LocalDate start = from == null || from.isBefore(earliest) ? earliest : from;
        BigDecimal volume = orderVolume(orderId);
        Map<LoadKey, CrewLoad> load = loads(start, start.plusDays(DeliveryPlanner.MAX_SEARCH_DAYS), orderId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("volume_m3", volume);
        result.put("slots", planner.findSlots(volume, start, crews(), load, 3, DeliveryPlanner.MAX_SEARCH_DAYS));
        return result;
    }

    @Transactional
    public Map<String, Object> schedule(long orderId, LocalDate date) {
        checkOrder(orderId);
        BigDecimal volume = orderVolume(orderId);
        LocalDate earliest = earliestFor(orderId);
        DeliverySlot slot;
        if (date != null) {
            if (date.isBefore(earliest)) {
                throw new ValidationException("Доставка возможна не раньше " + earliest);
            }
            slot = planner.crewForDate(volume, date, crews(), loads(date, date, orderId)).orElse(null);
        } else {
            LocalDate start = earliest;
            Map<LoadKey, CrewLoad> load = loads(start, start.plusDays(DeliveryPlanner.MAX_SEARCH_DAYS), orderId);
            slot = planner.findSlots(volume, start, crews(), load, 1, DeliveryPlanner.MAX_SEARCH_DAYS).stream()
                    .findFirst().orElse(null);
        }
        if (slot == null) {
            throw new ConflictException("CREW_UNAVAILABLE", "Нет свободной бригады на эту дату");
        }
        jdbc.update("UPDATE delivery SET scheduled_date = :date, crew_id = :crew WHERE order_id = :id",
                Map.of("date", slot.date(), "crew", slot.crewId(), "id", orderId));
        @SuppressWarnings("unchecked")
        Map<String, Object> delivery = (Map<String, Object>) orders.detail(orderId).get("delivery");
        return delivery;
    }

    /** График доставок на дату, сгруппированный по бригадам. */
    public Map<String, Object> deliveries(LocalDate date) {
        List<Map<String, Object>> rows = Rows.normalize(jdbc.queryForList("""
                SELECT d.crew_id, cr.name AS crew, o.id AS order_id, o.number, c.full_name AS customer, c.phone,
                       d.address, d.floor, d.has_elevator, d.need_assembly, d.status
                FROM delivery d JOIN orders o ON o.id = d.order_id JOIN customer c ON c.id = o.customer_id
                JOIN crew cr ON cr.id = d.crew_id
                WHERE d.scheduled_date = :date AND d.status <> 'cancelled'
                ORDER BY d.crew_id, o.number
                """, Map.of("date", date)));
        Map<Object, Map<String, Object>> groups = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            Map<String, Object> crew = groups.computeIfAbsent(row.get("crew_id"), k -> {
                Map<String, Object> g = new LinkedHashMap<>();
                g.put("crew_id", row.get("crew_id"));
                g.put("crew", row.get("crew"));
                g.put("orders", new ArrayList<Map<String, Object>>());
                return g;
            });
            Map<String, Object> order = new LinkedHashMap<>(row);
            order.remove("crew_id");
            order.remove("crew");
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> list = (List<Map<String, Object>>) crew.get("orders");
            list.add(order);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("date", date);
        result.put("crews", new ArrayList<>(groups.values()));
        return result;
    }
}
