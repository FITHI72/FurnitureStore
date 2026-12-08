package ru.mirea.furniture.web;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.mirea.furniture.catalog.CatalogSearch;
import ru.mirea.furniture.catalog.PageResult;
import ru.mirea.furniture.catalog.ProductCriteria;
import ru.mirea.furniture.common.ValidationException;
import ru.mirea.furniture.security.CurrentUser;
import ru.mirea.furniture.security.RequireRoles;
import ru.mirea.furniture.security.Roles;
import ru.mirea.furniture.service.AuthService;
import ru.mirea.furniture.service.CatalogService;

/** Вход в систему, каталог, акции. */
@RestController
@RequestMapping("/api")
public class AuthCatalogController {

    private final AuthService auth;
    private final CatalogService catalog;

    public AuthCatalogController(AuthService auth, CatalogService catalog) {
        this.auth = auth;
        this.catalog = catalog;
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok", "implementation", "java");
    }

    @PostMapping("/auth/login")
    public Map<String, Object> login(@RequestBody Bodies.Login body) {
        return auth.login(Requests.text(body.login(), "login", 50), Requests.text(body.password(), "password", 100));
    }

    @GetMapping("/auth/me")
    @RequireRoles
    public CurrentUser me(@RequestAttribute(CurrentUser.ATTRIBUTE) CurrentUser user) {
        return user;
    }

    @GetMapping("/categories")
    @RequireRoles({Roles.CONSULTANT, Roles.CASHIER, Roles.ADMIN})
    public List<Map<String, Object>> categories() {
        return catalog.categories();
    }

    @GetMapping("/filters")
    @RequireRoles({Roles.CONSULTANT, Roles.CASHIER, Roles.ADMIN})
    public Map<String, Object> filters() {
        return catalog.filters();
    }

    @GetMapping("/products")
    @RequireRoles({Roles.CONSULTANT, Roles.CASHIER, Roles.ADMIN})
    public PageResult<Map<String, Object>> products(
            @RequestParam(required = false) String q,
            @RequestParam(name = "category_id", required = false) Long categoryId,
            @RequestParam(name = "price_min", required = false) BigDecimal priceMin,
            @RequestParam(name = "price_max", required = false) BigDecimal priceMax,
            @RequestParam(name = "max_width", required = false) Integer maxWidth,
            @RequestParam(name = "max_depth", required = false) Integer maxDepth,
            @RequestParam(name = "max_height", required = false) Integer maxHeight,
            @RequestParam(required = false) String material,
            @RequestParam(required = false) String color,
            @RequestParam(name = "in_stock", required = false) String inStock,
            @RequestParam(required = false, defaultValue = "name") String sort,
            @RequestParam(required = false, defaultValue = "1") int page,
            @RequestParam(name = "page_size", required = false, defaultValue = "20") int pageSize) {
        if (page < 1 || pageSize < 1) {
            throw new ValidationException("page и page_size должны быть не меньше 1");
        }
        ProductCriteria criteria = new ProductCriteria()
                .text(q)
                .category(categoryId)
                .priceBetween(priceMin, priceMax)
                .fitsInto(maxWidth, maxDepth, maxHeight)
                .material(material)
                .color(color)
                .inStockOnly(isTrue(inStock));
        return catalog.search(criteria, sort, page, Math.min(pageSize, CatalogSearch.MAX_PAGE_SIZE));
    }

    public static boolean isTrue(String value) {
        return value != null && List.of("1", "true", "yes").contains(value.toLowerCase());
    }

    @GetMapping("/products/{id}")
    @RequireRoles({Roles.CONSULTANT, Roles.CASHIER, Roles.ADMIN})
    public Map<String, Object> product(@PathVariable long id) {
        return catalog.product(id);
    }

    @GetMapping("/promotions")
    @RequireRoles({Roles.CONSULTANT, Roles.CASHIER, Roles.ADMIN})
    public List<Map<String, Object>> promotions(@RequestParam(required = false) String active) {
        return catalog.promotions(isTrue(active));
    }
}
