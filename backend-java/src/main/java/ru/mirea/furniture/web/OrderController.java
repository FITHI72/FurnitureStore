package ru.mirea.furniture.web;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import ru.mirea.furniture.pricing.Quote;
import ru.mirea.furniture.security.CurrentUser;
import ru.mirea.furniture.security.RequireRoles;
import ru.mirea.furniture.security.Roles;
import ru.mirea.furniture.service.OrderService;
import ru.mirea.furniture.stock.AvailabilityReport;

/** Касса: наличие, расчёт стоимости, заказы, оплаты. */
@RestController
@RequestMapping("/api")
public class OrderController {

    private final OrderService orders;

    public OrderController(OrderService orders) {
        this.orders = orders;
    }

    @PostMapping("/availability")
    @RequireRoles({Roles.CASHIER, Roles.ADMIN})
    public AvailabilityReport availability(@RequestBody Bodies.Items body) {
        return orders.availability(Requests.items(body.items()));
    }

    @PostMapping("/pricing/quote")
    @RequireRoles({Roles.CASHIER, Roles.ADMIN})
    public Quote quote(@RequestBody Bodies.QuoteBody body) {
        if (body.customerId() != null) {
            Requests.positiveId(body.customerId(), "customer_id");
        }
        return orders.quote(Requests.items(body.items()), body.customerId(),
                Requests.delivery(body.delivery(), false), Boolean.TRUE.equals(body.assembly()));
    }

    @PostMapping("/orders")
    @ResponseStatus(HttpStatus.CREATED)
    @RequireRoles({Roles.CASHIER, Roles.ADMIN})
    public Map<String, Object> create(@RequestBody Bodies.OrderBody body,
                                      @RequestAttribute(CurrentUser.ATTRIBUTE) CurrentUser user) {
        return orders.create(body.selectionCode(), Requests.positiveId(body.customerId(), "customer_id"),
                Requests.items(body.items()), Requests.delivery(body.delivery(), true), user.id());
    }

    @GetMapping("/orders")
    @RequireRoles({Roles.CASHIER, Roles.ADMIN})
    public List<Map<String, Object>> list(
            @RequestParam(required = false) String status,
            @RequestParam(name = "date_from", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate from,
            @RequestParam(name = "date_to", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate to,
            @RequestParam(required = false) String q) {
        return orders.list(status, from, to, q);
    }

    @GetMapping("/orders/{id}")
    @RequireRoles({Roles.CASHIER, Roles.ADMIN})
    public Map<String, Object> detail(@PathVariable long id) {
        return orders.detail(id);
    }

    @PostMapping("/orders/{id}/payments")
    @ResponseStatus(HttpStatus.CREATED)
    @RequireRoles({Roles.CASHIER, Roles.ADMIN})
    public Map<String, Object> pay(@PathVariable long id, @RequestBody Bodies.Payment body) {
        return orders.pay(id, body.kind(), body.method());
    }

    @PostMapping("/orders/{id}/ship")
    @RequireRoles({Roles.CASHIER, Roles.ADMIN})
    public Map<String, Object> ship(@PathVariable long id) {
        return orders.ship(id);
    }

    @PostMapping("/orders/{id}/complete")
    @RequireRoles({Roles.CASHIER, Roles.ADMIN})
    public Map<String, Object> complete(@PathVariable long id) {
        return orders.complete(id);
    }

    @PostMapping("/orders/{id}/cancel")
    @RequireRoles({Roles.CASHIER, Roles.ADMIN})
    public Map<String, Object> cancel(@PathVariable long id) {
        return orders.cancel(id);
    }
}
