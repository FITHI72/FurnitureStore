package ru.mirea.furniture.stock;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Позиция из запроса: товар и количество. */
public record ItemRequest(Long productId, Integer quantity) {

    /** Объединяет повторяющиеся товары, сохраняя порядок первого появления. */
    public static List<ItemRequest> merge(List<ItemRequest> items) {
        Map<Long, Integer> merged = new LinkedHashMap<>();
        for (ItemRequest item : items) {
            merged.merge(item.productId(), item.quantity(), Integer::sum);
        }
        List<ItemRequest> result = new ArrayList<>();
        merged.forEach((id, qty) -> result.add(new ItemRequest(id, qty)));
        return result;
    }
}
