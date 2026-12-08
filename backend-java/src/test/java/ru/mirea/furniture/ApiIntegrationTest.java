package ru.mirea.furniture;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * Интеграционные тесты API на отдельной базе frt_test_java, которая пересоздаётся из db/*.sql.
 * Сценарии повторяют бизнес-процесс из BPMN-модели. Если PostgreSQL не запущен, тесты пропускаются.
 */
@SpringBootTest
@AutoConfigureMockMvc
@EnabledIf("databaseAvailable")
class ApiIntegrationTest {

    private static final String HOST = env("DB_HOST", "localhost");
    private static final String PORT = env("DB_PORT", "5432");
    private static final String USER = env("DB_USER", "frt");
    private static final String PASSWORD = env("DB_PASSWORD", "frt");
    private static final String TEST_DB = "frt_test_java";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    /** Ответ: HTTP-статус и тело. */
    private record Response(int status, JsonNode body) {
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }

    private static String url(String db) {
        return "jdbc:postgresql://" + HOST + ":" + PORT + "/" + db;
    }

    static boolean databaseAvailable() {
        try (Connection ignored = DriverManager.getConnection(url("postgres"), USER, PASSWORD)) {
            return true;
        } catch (SQLException e) {
            return false;
        }
    }

    @DynamicPropertySource
    static void testDatabase(DynamicPropertyRegistry registry) throws Exception {
        try (Connection admin = DriverManager.getConnection(url("postgres"), USER, PASSWORD);
             Statement st = admin.createStatement()) {
            st.execute("DROP DATABASE IF EXISTS " + TEST_DB + " WITH (FORCE)");
            st.execute("CREATE DATABASE " + TEST_DB);
        }
        Path db = Path.of("..", "db");
        try (Connection conn = DriverManager.getConnection(url(TEST_DB), USER, PASSWORD);
             Statement st = conn.createStatement()) {
            st.execute(Files.readString(db.resolve("01_schema.sql"), StandardCharsets.UTF_8));
            st.execute(Files.readString(db.resolve("02_seed.sql"), StandardCharsets.UTF_8));
        }
        registry.add("spring.datasource.url", () -> url(TEST_DB));
        registry.add("spring.datasource.username", () -> USER);
        registry.add("spring.datasource.password", () -> PASSWORD);
    }

    // ------------------------------------------------------------------ вспомогательные методы

    private Response call(HttpMethod method, String path, String token, Object body) throws Exception {
        MockHttpServletRequestBuilder request = MockMvcRequestBuilders.request(method, "/api" + path);
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        MvcResult result = mvc.perform(request).andReturn();
        String text = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        return new Response(result.getResponse().getStatus(), text.isEmpty() ? null : json.readTree(text));
    }

    private Response get(String path, String token) throws Exception {
        return call(HttpMethod.GET, path, token, null);
    }

    private Response post(String path, String token, Object body) throws Exception {
        return call(HttpMethod.POST, path, token, body);
    }

    private String login(String user) throws Exception {
        Response r = post("/auth/login", null, Map.of("login", user, "password", "1234"));
        assertThat(r.status()).isEqualTo(200);
        return r.body().get("token").asText();
    }

    private long newCustomer(String token, String phone) throws Exception {
        Response r = post("/customers", token, Map.of("full_name", "Тестовый Покупатель", "phone", phone));
        assertThat(r.status()).isEqualTo(201);
        return r.body().get("id").asLong();
    }

    /** {тип места хранения → [остаток, резерв]}. */
    private Map<String, List<Integer>> stockOf(String token, long productId) throws Exception {
        JsonNode stock = get("/products/" + productId, token).body().get("stock");
        Map<String, List<Integer>> result = new java.util.HashMap<>();
        stock.forEach(s -> result.put(s.get("type").asText(),
                List.of(s.get("quantity").asInt(), s.get("reserved").asInt())));
        return result;
    }

    private static List<Map<String, Object>> items(long... pairs) {
        List<Map<String, Object>> list = new java.util.ArrayList<>();
        for (int i = 0; i < pairs.length; i += 2) {
            list.add(Map.of("product_id", pairs[i], "quantity", pairs[i + 1]));
        }
        return list;
    }

    // ------------------------------------------------------------------ доступ

    @Test
    void wrongPasswordIsRejected() throws Exception {
        Response r = post("/auth/login", null, Map.of("login", "cashier1", "password", "0000"));
        assertThat(r.status()).isEqualTo(401);
        assertThat(r.body().at("/error/code").asText()).isEqualTo("UNAUTHORIZED");
    }

    @Test
    void rolesAndTokensAreChecked() throws Exception {
        assertThat(get("/products", null).status()).isEqualTo(401);
        assertThat(get("/products", "broken").status()).isEqualTo(401);
        Response forbidden = get("/orders", login("consultant1"));
        assertThat(forbidden.status()).isEqualTo(403);
        assertThat(forbidden.body().at("/error/code").asText()).isEqualTo("FORBIDDEN");
        assertThat(get("/auth/me", login("admin")).body().get("role").asText()).isEqualTo("admin");
        assertThat(get("/nothing", login("admin")).body().at("/error/code").asText()).isEqualTo("NOT_FOUND");
        assertThat(get("/health", null).body().get("implementation").asText()).isEqualTo("java");
    }

    // ------------------------------------------------------------------ каталог

    @Test
    void catalogFilterSortAndPages() throws Exception {
        String token = login("consultant1");
        JsonNode page = get("/products?category_id=1&max_width=230&sort=price_asc", token).body();
        List<Double> prices = new java.util.ArrayList<>();
        page.get("items").forEach(p -> {
            prices.add(p.get("price").asDouble());
            assertThat(p.get("width_cm").asInt()).isLessThanOrEqualTo(230);
        });
        assertThat(prices).isNotEmpty().isSorted();
        JsonNode second = get("/products?page=2&page_size=15", token).body();
        assertThat(second.get("total").asInt()).isEqualTo(40);
        assertThat(second.get("items").size()).isEqualTo(15);
        assertThat(get("/products?price_min=abc", token).status()).isEqualTo(400);
        assertThat(get("/products/1", token).body().get("sku").asText()).isEqualTo("D-001");
        assertThat(get("/products/9999", token).status()).isEqualTo(404);
        int count = 0;
        for (JsonNode c : get("/categories", token).body()) {
            count += c.get("product_count").asInt();
        }
        assertThat(count).isEqualTo(40);
        assertThat(get("/promotions", token).body().size()).isEqualTo(4);
        assertThat(get("/filters", token).body().get("materials").size()).isPositive();
    }

    // ------------------------------------------------------------------ основной сценарий

    @Test
    void fullSaleWithDelivery() throws Exception {
        String consultant = login("consultant1");
        String cashier = login("cashier1");

        // 1. консультант формирует подборку на планшете
        Response sel = post("/selections", consultant, Map.of("items", items(2, 1, 25, 1)));
        assertThat(sel.status()).isEqualTo(201);
        String code = sel.body().get("code").asText();
        assertThat(code).startsWith("П-");

        // 2. кассир открывает подборку по номеру
        assertThat(get("/selections/" + code, cashier).body().get("subtotal").asDouble()).isEqualTo(69980.0);

        // 3. покупатель и расчёт стоимости
        long customerId = newCustomer(cashier, "+7 901 111-22-33");
        Map<String, Object> delivery = Map.of("address", "г. Москва, ул. Тестовая, д. 1", "zone_id", 2, "floor", 5,
                "has_elevator", false, "need_assembly", true);
        JsonNode quote = post("/pricing/quote", cashier, Map.of("customer_id", customerId, "items", items(2, 1, 25, 1),
                "delivery", delivery, "assembly", true)).body();
        assertThat(quote.get("delivery_cost").asDouble()).isEqualTo(3700.0);
        assertThat(quote.get("assembly_cost").asDouble()).isEqualTo(1499.0);

        // 4. оформление заказа — товар резервируется
        int reservedBefore = stockOf(cashier, 2).get("warehouse").get(1);
        int quantityBefore = stockOf(cashier, 2).get("warehouse").get(0);
        Response order = post("/orders", cashier, Map.of("selection_code", code, "customer_id", customerId,
                "items", items(2, 1, 25, 1), "delivery", delivery));
        assertThat(order.status()).isEqualTo(201);
        long orderId = order.body().get("id").asLong();
        double total = order.body().get("total").asDouble();
        assertThat(order.body().get("status").asText()).isEqualTo("reserved");
        assertThat(total).isEqualTo(quote.get("total").asDouble());
        assertThat(stockOf(cashier, 2).get("warehouse").get(1)).isEqualTo(reservedBefore + 1);
        assertThat(get("/selections/" + code, cashier).body().get("status").asText()).isEqualTo("converted");

        // 5. предоплата 50 %
        Response pay = post("/orders/" + orderId + "/payments", cashier,
                Map.of("kind", "prepayment", "method", "card"));
        assertThat(pay.status()).isEqualTo(201);
        assertThat(pay.body().get("order_status").asText()).isEqualTo("partially_paid");
        assertThat(pay.body().get("paid_total").asDouble() + pay.body().get("due").asDouble()).isEqualTo(total);

        // 6. доставка не раньше чем через 2 дня
        JsonNode slots = get("/delivery/slots?order_id=" + orderId, cashier).body();
        assertThat(slots.get("slots").size()).isEqualTo(3);
        assertThat(LocalDate.parse(slots.at("/slots/0/date").asText())).isAfterOrEqualTo(LocalDate.now().plusDays(2));
        Response planned = post("/orders/" + orderId + "/delivery/schedule", cashier, null);
        assertThat(planned.status()).isEqualTo(200);
        assertThat(planned.body().get("crew_id").isNull()).isFalse();
        JsonNode schedule = get("/deliveries?date=" + planned.body().get("scheduled_date").asText(), cashier).body();
        assertThat(schedule.toString()).contains("\"order_id\":" + orderId);

        // 7. отгрузка: остаток и резерв уменьшаются
        assertThat(post("/orders/" + orderId + "/ship", cashier, null).body().get("status").asText())
                .isEqualTo("shipped");
        assertThat(stockOf(cashier, 2).get("warehouse")).containsExactly(quantityBefore - 1, reservedBefore);

        // 8. закрыть нельзя, пока не оплачен остаток
        assertThat(post("/orders/" + orderId + "/complete", cashier, null).status()).isEqualTo(409);
        JsonNode balance = post("/orders/" + orderId + "/payments", cashier,
                Map.of("kind", "balance", "method", "cash")).body();
        assertThat(balance.get("due").asDouble()).isZero();
        assertThat(balance.get("order_status").asText()).isEqualTo("shipped");

        // 9. заказ выполнен, сумма покупок клиента выросла
        JsonNode done = post("/orders/" + orderId + "/complete", cashier, null).body();
        assertThat(done.get("status").asText()).isEqualTo("completed");
        assertThat(done.at("/delivery/status").asText()).isEqualTo("delivered");
        JsonNode card = get("/customers/" + customerId, cashier).body();
        assertThat(card.get("total_spent").asDouble()).isEqualTo(total);
        assertThat(card.at("/orders/0/id").asLong()).isEqualTo(orderId);
    }

    @Test
    void cancelReleasesReserve() throws Exception {
        String cashier = login("cashier2");
        long customerId = newCustomer(cashier, "+7 901 222-33-44");
        Map<String, List<Integer>> before = stockOf(cashier, 3);
        JsonNode order = post("/orders", cashier, Map.of("customer_id", customerId, "items", items(3, 1))).body();
        assertThat(order.get("delivery").isNull()).isTrue();
        post("/orders/" + order.get("id").asLong() + "/payments", cashier, Map.of("kind", "full", "method", "card"));
        JsonNode cancelled = post("/orders/" + order.get("id").asLong() + "/cancel", cashier, null).body();
        assertThat(cancelled.get("status").asText()).isEqualTo("cancelled");
        assertThat(stockOf(cashier, 3)).isEqualTo(before);
        assertThat(post("/orders/" + order.get("id").asLong() + "/cancel", cashier, null).status()).isEqualTo(409);
    }

    @Test
    void orderWaitsForSupply() throws Exception {
        String cashier = login("cashier1");
        long productId = -1;
        for (JsonNode s : get("/stock?low=true", cashier).body()) {
            if (s.get("available").asInt() == 0) {
                productId = s.get("product_id").asLong();
                break;
            }
        }
        assertThat(productId).isPositive();
        long customerId = newCustomer(cashier, "+7 901 333-44-55");
        JsonNode check = post("/availability", cashier, Map.of("items", items(productId, 2))).body();
        assertThat(check.get("all_available").asBoolean()).isFalse();
        assertThat(check.at("/items/0/status").asText()).isEqualTo("absent");

        JsonNode order = post("/orders", cashier, Map.of("customer_id", customerId, "items", items(productId, 2)))
                .body();
        long orderId = order.get("id").asLong();
        assertThat(order.at("/supply_requests/0/status").asText()).isEqualTo("sent");
        Response paid = post("/orders/" + orderId + "/payments", cashier, Map.of("kind", "full", "method", "card"));
        assertThat(paid.body().get("order_status").asText()).isEqualTo("awaiting_supply");
        assertThat(post("/orders/" + orderId + "/ship", cashier, null).status()).isEqualTo(409);

        long requestId = order.at("/supply_requests/0/id").asLong();
        assertThat(post("/supply-requests/" + requestId + "/receive", cashier, null).body().get("status").asText())
                .isEqualTo("received");
        JsonNode detail = get("/orders/" + orderId, cashier).body();
        assertThat(detail.get("status").asText()).isEqualTo("paid");
        detail.get("items").forEach(i -> assertThat(i.get("warehouse_id").isNull()).isFalse());
        assertThat(post("/orders/" + orderId + "/ship", cashier, null).body().get("status").asText())
                .isEqualTo("shipped");
    }

    @Test
    void deliveryWaitsForSupply() throws Exception {
        String cashier = login("cashier1");
        long productId = -1;
        for (JsonNode s : get("/stock?low=true", cashier).body()) {
            if (s.get("available").asInt() == 0) {
                productId = s.get("product_id").asLong();
            }
        }
        long customerId = newCustomer(cashier, "+7 901 666-77-88");
        JsonNode order = post("/orders", cashier, Map.of("customer_id", customerId, "items", items(productId, 1),
                "delivery", Map.of("address", "г. Москва, ул. Тестовая, д. 2", "zone_id", 1))).body();
        LocalDate expected = LocalDate.parse(order.at("/supply_requests/0/expected_date").asText());
        long orderId = order.get("id").asLong();
        JsonNode slots = get("/delivery/slots?order_id=" + orderId, cashier).body();
        assertThat(LocalDate.parse(slots.at("/slots/0/date").asText())).isEqualTo(expected.plusDays(1));
        assertThat(post("/orders/" + orderId + "/delivery/schedule", cashier,
                Map.of("date", expected.minusDays(1).toString())).status()).isEqualTo(400);
    }

    // ------------------------------------------------------------------ проверки ввода

    @Test
    void paymentValidation() throws Exception {
        String cashier = login("cashier1");
        long customerId = newCustomer(cashier, "+7 901 444-55-66");
        long orderId = post("/orders", cashier, Map.of("customer_id", customerId, "items", items(33, 2)))
                .body().get("id").asLong();
        String url = "/orders/" + orderId + "/payments";
        assertThat(post(url, cashier, Map.of("kind", "gift", "method", "card")).status()).isEqualTo(400);
        assertThat(post(url, cashier, Map.of("kind", "prepayment", "method", "installment")).status()).isEqualTo(400);
        assertThat(post(url, cashier, Map.of("kind", "balance", "method", "card")).status()).isEqualTo(409);
        assertThat(post(url, cashier, Map.of("kind", "full", "method", "installment")).status()).isEqualTo(201);
        assertThat(post(url, cashier, Map.of("kind", "full", "method", "card")).status()).isEqualTo(409);
    }

    @Test
    void orderValidation() throws Exception {
        String cashier = login("cashier1");
        assertThat(post("/orders", cashier, Map.of("customer_id", 1, "items", items(999, 1))).status()).isEqualTo(400);
        assertThat(post("/orders", cashier, Map.of("customer_id", 1, "items", List.of())).status()).isEqualTo(400);
        assertThat(post("/orders", cashier, Map.of("customer_id", 999, "items", items(1, 1))).status())
                .isEqualTo(404);
        assertThat(post("/orders", cashier, "not json").status()).isEqualTo(400);
    }

    @Test
    void duplicatePhoneIsRejected() throws Exception {
        String cashier = login("cashier1");
        newCustomer(cashier, "+7 901 555-66-77");
        Response again = post("/customers", cashier, Map.of("full_name", "Дубль", "phone", "+7 901 555-66-77"));
        assertThat(again.status()).isEqualTo(409);
        assertThat(get("/customers?phone=5556677", cashier).body().size()).isEqualTo(1);
    }

    @Test
    void selectionLifecycle() throws Exception {
        String consultant = login("consultant2");
        String code = post("/selections", consultant, Map.of("items", items(5, 1))).body().get("code").asText();
        Response updated = call(HttpMethod.PUT, "/selections/" + code + "/items", consultant,
                Map.of("items", items(5, 2, 10, 1)));
        assertThat(updated.body().get("items").size()).isEqualTo(2);
        assertThat(get("/selections?status=open", consultant).body().toString()).contains(code);
        assertThat(post("/selections/" + code + "/cancel", consultant, null).body().get("status").asText())
                .isEqualTo("cancelled");
        assertThat(call(HttpMethod.PUT, "/selections/" + code + "/items", consultant, Map.of("items", items(5, 1)))
                .status()).isEqualTo(409);
    }

    // ------------------------------------------------------------------ отчёты

    @Test
    void reports() throws Exception {
        String admin = login("admin");
        String period = "date_from=2026-10-01&date_to=2030-01-01";
        assertThat(get("/reports/sales?" + period + "&group_by=day", admin).body().get("rows").size()).isPositive();
        assertThat(get("/reports/sales?" + period + "&group_by=category", admin).body().get("rows").size())
                .isPositive();
        JsonNode top = get("/reports/top-products?" + period + "&limit=5", admin).body().get("items");
        assertThat(top.size()).isEqualTo(5);
        assertThat(top.get(0).get("quantity").asInt()).isGreaterThanOrEqualTo(top.get(4).get("quantity").asInt());
        JsonNode abc = get("/reports/abc?" + period, admin).body();
        assertThat(abc.get("items").size()).isEqualTo(40);
        double share = 0;
        for (JsonNode s : abc.get("summary")) {
            share += s.get("share").asDouble();
        }
        assertThat(share).isBetween(99.95, 100.05);
        assertThat(get("/reports/sales?group_by=week", admin).status()).isEqualTo(400);
    }
}
