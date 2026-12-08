package ru.mirea.furniture.stock;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;
import ru.mirea.furniture.domain.StockPlace;

/**
 * Жадное распределение: сначала центральный склад, затем торговый зал
 * (выставочный образец продаётся в последнюю очередь). Сложность O(w log w).
 */
@Component
public class WarehouseFirstStrategy implements AllocationStrategy {

    private static final Comparator<StockPlace> ORDER = Comparator
            .comparingInt((StockPlace place) -> place.type().priority())
            .thenComparingLong(StockPlace::warehouseId);

    @Override
    public Allocation allocate(int requested, List<StockPlace> places) {
        List<AllocationPart> parts = new ArrayList<>();
        int left = requested;
        for (StockPlace place : places.stream().sorted(ORDER).toList()) {
            if (left == 0) {
                break;
            }
            int take = Math.min(left, Math.max(place.free(), 0));
            if (take > 0) {
                parts.add(new AllocationPart(place.warehouseId(), take));
                left -= take;
            }
        }
        return new Allocation(parts, left);
    }
}
