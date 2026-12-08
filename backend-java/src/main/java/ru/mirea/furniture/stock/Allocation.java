package ru.mirea.furniture.stock;

import java.util.List;

/** Результат распределения: части по местам хранения и недостающее количество. */
public record Allocation(List<AllocationPart> parts, int missing) {

    public int allocated() {
        return parts.stream().mapToInt(AllocationPart::quantity).sum();
    }
}
