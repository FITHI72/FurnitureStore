package ru.mirea.furniture.web;

import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import ru.mirea.furniture.security.CurrentUser;
import ru.mirea.furniture.security.RequireRoles;
import ru.mirea.furniture.security.Roles;
import ru.mirea.furniture.service.CustomerService;
import ru.mirea.furniture.service.SelectionService;

/** Подборки консультанта и покупатели. */
@RestController
@RequestMapping("/api")
public class PeopleController {

    private final SelectionService selections;
    private final CustomerService customers;

    public PeopleController(SelectionService selections, CustomerService customers) {
        this.selections = selections;
        this.customers = customers;
    }

    @PostMapping("/selections")
    @ResponseStatus(HttpStatus.CREATED)
    @RequireRoles({Roles.CONSULTANT, Roles.ADMIN})
    public Map<String, Object> createSelection(@RequestBody Bodies.Items body,
                                               @RequestAttribute(CurrentUser.ATTRIBUTE) CurrentUser user) {
        return selections.create(Requests.items(body.items()), user.id());
    }

    @GetMapping("/selections")
    @RequireRoles({Roles.CONSULTANT, Roles.CASHIER, Roles.ADMIN})
    public List<Map<String, Object>> listSelections(@RequestParam(required = false) String status) {
        return selections.list(status);
    }

    @GetMapping("/selections/{code}")
    @RequireRoles({Roles.CONSULTANT, Roles.CASHIER, Roles.ADMIN})
    public Map<String, Object> selection(@PathVariable String code) {
        return selections.detail(code);
    }

    @PutMapping("/selections/{code}/items")
    @RequireRoles({Roles.CONSULTANT, Roles.CASHIER, Roles.ADMIN})
    public Map<String, Object> updateSelection(@PathVariable String code, @RequestBody Bodies.Items body) {
        return selections.updateItems(code, Requests.items(body.items()));
    }

    @PostMapping("/selections/{code}/cancel")
    @RequireRoles({Roles.CONSULTANT, Roles.CASHIER, Roles.ADMIN})
    public Map<String, Object> cancelSelection(@PathVariable String code) {
        return selections.cancel(code);
    }

    @GetMapping("/customers")
    @RequireRoles({Roles.CASHIER, Roles.ADMIN})
    public List<Map<String, Object>> findCustomers(@RequestParam(required = false) String phone,
                                                   @RequestParam(required = false) String q) {
        return customers.search(phone, q);
    }

    @PostMapping("/customers")
    @ResponseStatus(HttpStatus.CREATED)
    @RequireRoles({Roles.CASHIER, Roles.ADMIN})
    public Map<String, Object> createCustomer(@RequestBody Bodies.NewCustomer body) {
        return customers.create(body.fullName(), body.phone(), body.email());
    }

    @GetMapping("/customers/{id}")
    @RequireRoles({Roles.CASHIER, Roles.ADMIN})
    public Map<String, Object> customer(@PathVariable long id) {
        return customers.card(id);
    }
}
