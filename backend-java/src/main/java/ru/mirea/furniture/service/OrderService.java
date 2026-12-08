package ru.mirea.furniture.service;

import java.math.BigDecimal;
import java.time.LocalDate;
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
import ru.mirea.furniture.domain.OrderStatus;
import ru.mirea.furniture.domain.Product;
import ru.mirea.furniture.payment.PaymentKind;
import ru.mirea.furniture.payment.PaymentMethod;
import ru.mirea.furniture.payment.PaymentMethods;
import ru.mirea.furniture.pricing.OrderLine;
import ru.mirea.furniture.pricing.Quote;
import ru.mirea.furniture.repository.CustomerRepository;
import ru.mirea.furniture.repository.ProductRepository;
import ru.mirea.furniture.repository.StockRepository;
import ru.mirea.furniture.stock.AllocationPart;
import ru.mirea.furniture.stock.AvailabilityChecker;
import ru.mirea.furniture.stock.AvailabilityReport;
import ru.mirea.furniture.stock.ItemAvailability;
import ru.mirea.furniture.stock.ItemRequest;
import ru.mirea.furniture.web.DeliveryRequest;

/** Касса: наличие, расчёт стоимости, оформление заказа, оплата и смена статусов. */
@Service
public class OrderService {

    private final NamedParameterJdbcTemplate jdbc;
    private final ProductRepository products;
    private final CustomerRepository customers;
    private final StockRepository stock;
    private final PricingService pricing;
    private final AvailabilityChecker checker;

    public OrderService(NamedParameterJdbcTemplate jdbc, ProductRepository products, CustomerRepository customers,
                        StockRepository stock, PricingService pricing, AvailabilityChecker checker) {
        this.jdbc = jdbc;
        this.products = products;
        this.customers = customers;
        this.stock = stock;
        this.pricing = pricing;
        this.checker = checker;
    }

    /** Заказ, заблокированный для изменения: номер, покупатель, статус, сумма. */
    private record LockedOrder(long id, long customerId, OrderStatus status, BigDecimal total) {
    }

    public static List<OrderLine> lines(List<ItemRequest> items, Map<Long, Product> products) {
        return items.stream().map(i -> new OrderLine(products.get(i.productId()), i.quantity())).toList();
    }

    private static List<Long> ids(List<ItemRequest> items) {
        return items.stream().map(ItemRequest::productId).toList();
    }

    // ------------------------------------------------------------------ наличие и расчёт

    public AvailabilityReport availability(List<ItemRequest> items) {
        Map<Long, Product> found = products.findByIds(ids(items));
        return checker.check(items, found, stock.places(ids(items), false), LocalDate.now());
    }

    public Quote quote(List<ItemRequest> items, Long customerId, DeliveryRequest delivery, boolean withAssembly) {
        return pricing.quote(lines(items, products.findByIds(ids(items))), customerId, delivery, withAssembly);
    }

    // ------------------------------------------------------------------ оформление

    @Transactional
    public Map<String, Object> create(String selectionCode, long customerId, List<ItemRequest> items,
                                      DeliveryRequest delivery, long cashierId) {
        Long selectionId = null;
        if (selectionCode != null && !selectionCode.isBlank()) {
            Map<String, Object> sel = jdbc.queryForList(
                    "SELECT id, status FROM selection WHERE code = :code FOR UPDATE", Map.of("code", selectionCode))
                    .stream().findFirst().orElseThrow(() -> new NotFoundException("Подборка не найдена"));
            String status = (String) sel.get("status");
            if (!"open".equals(status) && !"transferred".equals(status)) {
                throw new ConflictException("INVALID_STATUS", "Подборка уже оформлена или отменена");
            }
            selectionId = ((Number) sel.get("id")).longValue();
        }
        customers.findById(customerId).orElseThrow(() -> new NotFoundException("Покупатель не найден"));
        Map<Long, Product> found = products.findByIds(ids(items));
        boolean withAssembly = delivery != null && delivery.assemblyOrDefault();
        Quote totals = pricing.quote(lines(items, found), customerId, delivery, withAssembly);
        // строки остатков блокируются, чтобы два кассира не зарезервировали один и тот же товар
        AvailabilityReport report = checker.check(items, found, stock.places(ids(items), true), LocalDate.now());

        Long orderId = jdbc.queryForObject("SELECT nextval(pg_get_serial_sequence('orders', 'id'))", Map.of(),
                Long.class);
        Map<String, Object> order = new HashMap<>();
        order.put("id", orderId);
        order.put("number", String.format("З-%05d", orderId));
        order.put("customer", customerId);
        order.put("cashier", cashierId);
        order.put("selection", selectionId);
        order.put("subtotal", totals.subtotal());
        order.put("discount", totals.discountAmount());
        order.put("source", totals.discount() == null ? null : totals.discount().source());
        order.put("delivery", totals.deliveryCost());
        order.put("assembly", totals.assemblyCost());
        order.put("total", totals.total());
        jdbc.update("""
                INSERT INTO orders (id, number, customer_id, cashier_id, selection_id, status, subtotal,
                                    discount_amount, discount_source, delivery_cost, assembly_cost, total)
                VALUES (:id, :number, :customer, :cashier, :selection, 'reserved', :subtotal,
                        :discount, :source, :delivery, :assembly, :total)
                """, order);

        for (ItemAvailability row : report.items()) {
            Product product = found.get(row.productId());
            for (AllocationPart part : row.allocation()) {                // резерв на складе или в зале
                insertItem(orderId, product, part.warehouseId(), part.quantity());
                stock.reserve(product.id(), part.warehouseId(), part.quantity());
            }
            if (row.missing() > 0) {                                      // недостающее — заявка поставщику
                insertItem(orderId, product, null, row.missing());
                jdbc.update("""
                        INSERT INTO supply_request (order_id, supplier_id, product_id, quantity, expected_date, status)
                        VALUES (:order, :supplier, :product, :qty, :expected, 'sent')
                        """, Map.of("order", orderId, "supplier", product.supplierId(), "product", product.id(),
                        "qty", row.missing(), "expected", row.expectedDate()));
            }
        }
        if (delivery != null) {
            jdbc.update("""
                    INSERT INTO delivery (order_id, address, zone_id, floor, has_elevator, need_assembly)
                    VALUES (:order, :address, :zone, :floor, :elevator, :assembly)
                    """, Map.of("order", orderId, "address", delivery.address().trim(), "zone", delivery.zoneId(),
                    "floor", delivery.floorOrDefault(), "elevator", delivery.elevatorOrDefault(),
                    "assembly", delivery.assemblyOrDefault()));
        }
        if (selectionId != null) {
            jdbc.update("UPDATE selection SET status = 'converted' WHERE id = :id", Map.of("id", selectionId));
        }
        return detail(orderId);
    }

    private void insertItem(long orderId, Product product, Long warehouseId, int quantity) {
        Map<String, Object> params = new HashMap<>();
        params.put("order", orderId);
        params.put("product", product.id());
        params.put("warehouse", warehouseId);
        params.put("qty", quantity);
        params.put("price", product.price());
        jdbc.update("""
                INSERT INTO order_item (order_id, product_id, warehouse_id, quantity, unit_price)
                VALUES (:order, :product, :warehouse, :qty, :price)
                """, params);
    }

    // ------------------------------------------------------------------ просмотр

    public List<Map<String, Object>> list(String status, LocalDate from, LocalDate to, String query) {
        String q = query == null ? "" : query.trim();
        Map<String, Object> params = new HashMap<>();
        params.put("status", status == null || status.isBlank() ? null : status);
        params.put("from", from);
        params.put("to", to);
        params.put("noQuery", q.isEmpty());
        params.put("q", "%" + q + "%");
        return Rows.normalize(jdbc.queryForList("""
                SELECT o.id, o.number, o.status, o.created_at, o.total, c.full_name AS customer, c.phone,
                       COALESCE((SELECT SUM(amount) FROM payment p WHERE p.order_id = o.id), 0) AS paid_total,
                       d.scheduled_date AS delivery_date
                FROM orders o JOIN customer c ON c.id = o.customer_id LEFT JOIN delivery d ON d.order_id = o.id
                WHERE (CAST(:status AS text) IS NULL OR o.status = :status)
                  AND (CAST(:from AS date) IS NULL OR o.created_at::date >= :from)
                  AND (CAST(:to AS date) IS NULL OR o.created_at::date <= :to)
                  AND (:noQuery OR o.number ILIKE :q OR c.full_name ILIKE :q OR c.phone LIKE :q)
                ORDER BY o.created_at DESC LIMIT 200
                """, params));
    }

    /** Заказ целиком: покупатель, позиции, платежи, доставка, заявки поставщику. */
    public Map<String, Object> detail(long orderId) {
        Map<String, Object> order = Rows.normalize(jdbc.queryForList("""
                SELECT o.id, o.number, o.status, o.created_at, o.subtotal, o.discount_amount, o.discount_source,
                       o.delivery_cost, o.assembly_cost, o.total,
                       c.id AS customer_id, c.full_name AS customer, c.phone AS customer_phone,
                       e.full_name AS cashier, s.code AS selection_code
                FROM orders o
                JOIN customer c ON c.id = o.customer_id
                JOIN employee e ON e.id = o.cashier_id
                LEFT JOIN selection s ON s.id = o.selection_id
                WHERE o.id = :id
                """, Map.of("id", orderId)).stream().findFirst()
                .orElseThrow(() -> new NotFoundException("Заказ не найден")));
        Map<String, Object> id = Map.of("id", orderId);
        order.put("items", Rows.normalize(jdbc.queryForList("""
                SELECT oi.id, oi.product_id, p.sku, p.name, oi.quantity, oi.unit_price,
                       oi.quantity * oi.unit_price AS sum, oi.warehouse_id, w.name AS warehouse
                FROM order_item oi JOIN product p ON p.id = oi.product_id
                LEFT JOIN warehouse w ON w.id = oi.warehouse_id
                WHERE oi.order_id = :id ORDER BY oi.id
                """, id)));
        List<Map<String, Object>> payments = Rows.normalize(jdbc.queryForList(
                "SELECT id, amount, method, kind, paid_at FROM payment WHERE order_id = :id ORDER BY paid_at, id", id));
        BigDecimal paid = payments.stream().map(p -> (BigDecimal) p.get("amount"))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        order.put("payments", payments);
        order.put("paid_total", paid);
        order.put("due", ((BigDecimal) order.get("total")).subtract(paid));
        order.put("delivery", Rows.normalize(jdbc.queryForList("""
                SELECT d.id, d.address, d.zone_id, z.name AS zone, d.floor, d.has_elevator, d.need_assembly,
                       d.scheduled_date, d.crew_id, cr.name AS crew, d.status
                FROM delivery d JOIN delivery_zone z ON z.id = d.zone_id LEFT JOIN crew cr ON cr.id = d.crew_id
                WHERE d.order_id = :id
                """, id).stream().findFirst().orElse(null)));
        order.put("supply_requests", Rows.normalize(jdbc.queryForList("""
                SELECT sr.id, sr.product_id, p.sku, sr.quantity, sr.expected_date, sr.status, s.name AS supplier
                FROM supply_request sr JOIN product p ON p.id = sr.product_id
                JOIN supplier s ON s.id = sr.supplier_id
                WHERE sr.order_id = :id ORDER BY sr.id
                """, id)));
        return order;
    }

    // ------------------------------------------------------------------ оплата и статусы

    private LockedOrder lock(long orderId) {
        return jdbc.query("SELECT id, customer_id, status, total FROM orders WHERE id = :id FOR UPDATE",
                Map.of("id", orderId), (rs, row) -> new LockedOrder(rs.getLong("id"), rs.getLong("customer_id"),
                        OrderStatus.fromCode(rs.getString("status")), rs.getBigDecimal("total")))
                .stream().findFirst().orElseThrow(() -> new NotFoundException("Заказ не найден"));
    }

    public BigDecimal paidTotal(long orderId) {
        return jdbc.queryForObject("SELECT COALESCE(SUM(amount), 0) FROM payment WHERE order_id = :id",
                Map.of("id", orderId), BigDecimal.class);
    }

    public boolean hasMissingItems(long orderId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM order_item WHERE order_id = :id AND warehouse_id IS NULL)",
                Map.of("id", orderId), Boolean.class));
    }

    private void setStatus(long orderId, OrderStatus status) {
        jdbc.update("UPDATE orders SET status = :status WHERE id = :id",
                Map.of("status", status.code(), "id", orderId));
    }

    @Transactional
    public Map<String, Object> pay(long orderId, String kindCode, String methodCode) {
        PaymentKind kind = PaymentKind.fromCode(kindCode).orElse(null);
        PaymentMethod method = PaymentMethods.fromCode(methodCode).orElse(null);
        if (kind == null || method == null) {
            throw new ValidationException(
                    "Нужны поля kind (full / prepayment / balance) и method (cash / card / installment)");
        }
        if (!method.supports(kind)) {
            throw new ValidationException("Рассрочка оформляется только на всю сумму");
        }
        LockedOrder order = lock(orderId);
        BigDecimal paid = paidTotal(orderId);
        if (!kind.isAllowedFor(order.status())) {
            throw new ConflictException("INVALID_STATUS", "Платёж «" + kind.code()
                    + "» недоступен для заказа в статусе «" + order.status().code() + "»");
        }
        if (kind == PaymentKind.BALANCE && paid.compareTo(order.total()) >= 0) {
            throw new ConflictException("INVALID_STATUS", "Заказ уже оплачен полностью");
        }
        BigDecimal amount = kind.amount(order.total(), paid);
        Map<String, Object> payment = Rows.normalize(jdbc.queryForMap("""
                INSERT INTO payment (order_id, amount, method, kind) VALUES (:order, :amount, :method, :kind)
                RETURNING id, amount, method, kind, paid_at
                """, Map.of("order", orderId, "amount", amount, "method", method.code(), "kind", kind.code())));
        BigDecimal newPaid = paid.add(amount);
        OrderStatus status = order.status().afterPayment(order.total(), newPaid, hasMissingItems(orderId));
        setStatus(orderId, status);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("payment", payment);
        result.put("order_status", status.code());
        result.put("paid_total", newPaid);
        result.put("due", order.total().subtract(newPaid));
        return result;
    }

    @Transactional
    public Map<String, Object> ship(long orderId) {
        LockedOrder order = lock(orderId);
        if (!order.status().canShip()) {
            throw new ConflictException("INVALID_STATUS",
                    "Отгрузить можно только оплаченный заказ (сейчас «" + order.status().code() + "»)");
        }
        stock.shipOrder(orderId);                                      // товар уходит со склада
        setStatus(orderId, OrderStatus.SHIPPED);
        jdbc.update("UPDATE delivery SET status = 'in_progress' WHERE order_id = :id", Map.of("id", orderId));
        return detail(orderId);
    }

    @Transactional
    public Map<String, Object> complete(long orderId) {
        LockedOrder order = lock(orderId);
        if (!order.status().canComplete(order.total(), paidTotal(orderId))) {
            throw new ConflictException("INVALID_STATUS", order.status() != OrderStatus.SHIPPED
                    ? "Заказ ещё не отгружен" : "Остаток по заказу не оплачен");
        }
        setStatus(orderId, OrderStatus.COMPLETED);
        jdbc.update("UPDATE delivery SET status = 'delivered' WHERE order_id = :id", Map.of("id", orderId));
        customers.addSpent(order.customerId(), order.total());
        return detail(orderId);
    }

    @Transactional
    public Map<String, Object> cancel(long orderId) {
        LockedOrder order = lock(orderId);
        if (!order.status().canCancel()) {
            throw new ConflictException("INVALID_STATUS",
                    "Заказ в статусе «" + order.status().code() + "» отменить нельзя");
        }
        stock.releaseOrder(orderId);
        Map<String, Object> id = Map.of("id", orderId);
        jdbc.update("""
                UPDATE supply_request SET status = 'cancelled' WHERE order_id = :id AND status IN ('created', 'sent')
                """, id);
        jdbc.update("UPDATE delivery SET status = 'cancelled' WHERE order_id = :id", id);
        setStatus(orderId, OrderStatus.CANCELLED);
        return detail(orderId);
    }
}
