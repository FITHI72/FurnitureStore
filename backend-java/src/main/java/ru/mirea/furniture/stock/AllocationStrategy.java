package ru.mirea.furniture.stock;

import java.util.List;
import ru.mirea.furniture.domain.StockPlace;

/** Стратегия выбора мест хранения, из которых резервируется товар. */
public interface AllocationStrategy {

    Allocation allocate(int requested, List<StockPlace> places);
}
