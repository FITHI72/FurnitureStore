package ru.mirea.furniture.web;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.mirea.furniture.domain.Crew;
import ru.mirea.furniture.security.RequireRoles;
import ru.mirea.furniture.security.Roles;
import ru.mirea.furniture.service.DeliveryService;
import ru.mirea.furniture.service.ReportService;
import ru.mirea.furniture.service.SupplyService;

/** Доставка, поставки, остатки, отчёты. */
@RestController
@RequestMapping("/api")
public class LogisticsController {

    private final DeliveryService delivery;
    private final SupplyService supply;
    private final ReportService reports;

    public LogisticsController(DeliveryService delivery, SupplyService supply, ReportService reports) {
        this.delivery = delivery;
        this.supply = supply;
        this.reports = reports;
    }

    @GetMapping("/delivery/zones")
    @RequireRoles({Roles.CONSULTANT, Roles.CASHIER, Roles.ADMIN})
    public List<Map<String, Object>> zones() {
        return delivery.zones();
    }

    @GetMapping("/delivery/crews")
    @RequireRoles({Roles.CASHIER, Roles.ADMIN})
    public List<Crew> crews() {
        return delivery.crews();
    }

    @GetMapping("/delivery/slots")
    @RequireRoles({Roles.CASHIER, Roles.ADMIN})
    public Map<String, Object> slots(@RequestParam(name = "order_id") long orderId,
                                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                                     LocalDate from) {
        return delivery.slots(orderId, from);
    }

    @PostMapping("/orders/{id}/delivery/schedule")
    @RequireRoles({Roles.CASHIER, Roles.ADMIN})
    public Map<String, Object> schedule(@PathVariable long id, @RequestBody(required = false) Bodies.Schedule body) {
        LocalDate date = body == null || body.date() == null || body.date().isBlank()
                ? null : Requests.date(body.date(), "date");
        return delivery.schedule(id, date);
    }

    @GetMapping("/deliveries")
    @RequireRoles({Roles.CASHIER, Roles.ADMIN})
    public Map<String, Object> deliveries(@RequestParam(required = false)
                                          @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return delivery.deliveries(date == null ? LocalDate.now() : date);
    }

    @GetMapping("/supply-requests")
    @RequireRoles({Roles.CASHIER, Roles.ADMIN})
    public List<Map<String, Object>> supplyRequests(@RequestParam(required = false) String status) {
        return supply.list(status);
    }

    @PostMapping("/supply-requests/{id}/receive")
    @RequireRoles({Roles.CASHIER, Roles.ADMIN})
    public Map<String, Object> receive(@PathVariable long id) {
        return supply.receive(id);
    }

    @GetMapping("/stock")
    @RequireRoles({Roles.CASHIER, Roles.ADMIN})
    public List<Map<String, Object>> stock(@RequestParam(required = false) String low) {
        return supply.stock(AuthCatalogController.isTrue(low));
    }

    @GetMapping("/reports/sales")
    @RequireRoles({Roles.CASHIER, Roles.ADMIN})
    public Map<String, Object> sales(
            @RequestParam(name = "date_from", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate from,
            @RequestParam(name = "date_to", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate to,
            @RequestParam(name = "group_by", required = false, defaultValue = "day") String groupBy) {
        return reports.sales(from, to, groupBy);
    }

    @GetMapping("/reports/top-products")
    @RequireRoles({Roles.CASHIER, Roles.ADMIN})
    public Map<String, Object> top(
            @RequestParam(name = "date_from", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate from,
            @RequestParam(name = "date_to", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate to,
            @RequestParam(required = false, defaultValue = "10") int limit) {
        return reports.topProducts(from, to, Math.max(1, limit));
    }

    @GetMapping("/reports/abc")
    @RequireRoles({Roles.CASHIER, Roles.ADMIN})
    public Map<String, Object> abc(
            @RequestParam(name = "date_from", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate from,
            @RequestParam(name = "date_to", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate to) {
        return reports.abc(from, to);
    }
}
