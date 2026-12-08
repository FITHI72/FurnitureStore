package ru.mirea.furniture.stock;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDate;
import java.util.List;

/** Наличие одной позиции. Поля поставщика заполняются, только если товара не хватает. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ItemAvailability(long productId, int requested, int available, String status,
                               List<AllocationPart> allocation, int missing, String supplier,
                               Integer leadTimeDays, LocalDate expectedDate) {
}
