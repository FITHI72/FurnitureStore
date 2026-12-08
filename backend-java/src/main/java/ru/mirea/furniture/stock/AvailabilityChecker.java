package ru.mirea.furniture.stock;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import ru.mirea.furniture.domain.Product;
import ru.mirea.furniture.domain.StockPlace;

/** Проверка наличия всех позиций заказа — O(k · w). */
@Component
public class AvailabilityChecker {

    private final AllocationStrategy strategy;

    public AvailabilityChecker(AllocationStrategy strategy) {
        this.strategy = strategy;
    }

    public static String status(int requested, int missing) {
        if (missing == 0) {
            return "in_stock";
        }
        return missing < requested ? "partial" : "absent";
    }

    public AvailabilityReport check(List<ItemRequest> items, Map<Long, Product> products,
                                    Map<Long, List<StockPlace>> places, LocalDate today) {
        List<ItemAvailability> result = new ArrayList<>();
        for (ItemRequest item : ItemRequest.merge(items)) {
            List<StockPlace> itemPlaces = places.getOrDefault(item.productId(), List.of());
            Allocation allocation = strategy.allocate(item.quantity(), itemPlaces);
            int available = itemPlaces.stream().mapToInt(p -> Math.max(p.free(), 0)).sum();
            Product product = products.get(item.productId());
            boolean missing = allocation.missing() > 0;
            result.add(new ItemAvailability(item.productId(), item.quantity(), available,
                    status(item.quantity(), allocation.missing()), allocation.parts(), allocation.missing(),
                    missing ? product.supplier() : null,
                    missing ? product.leadTimeDays() : null,
                    missing ? today.plusDays(product.leadTimeDays()) : null));
        }
        boolean all = result.stream().allMatch(r -> r.missing() == 0);
        return new AvailabilityReport(all, result);
    }
}
