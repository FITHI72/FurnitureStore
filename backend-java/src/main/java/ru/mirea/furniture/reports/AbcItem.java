package ru.mirea.furniture.reports;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;

/** Товар в ABC-анализе. */
public record AbcItem(long productId, String sku, String name, BigDecimal revenue, BigDecimal share,
                      BigDecimal cumulativeShare, @JsonProperty("class") String abcClass) {
}
