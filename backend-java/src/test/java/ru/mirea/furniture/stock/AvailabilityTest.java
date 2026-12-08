package ru.mirea.furniture.stock;

import static org.assertj.core.api.Assertions.assertThat;
import static ru.mirea.furniture.Fixtures.product;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ru.mirea.furniture.domain.PlaceType;
import ru.mirea.furniture.domain.StockPlace;

class AvailabilityTest {

    private static final StockPlace SHOWROOM = new StockPlace(1, PlaceType.SHOWROOM, 1);
    private static final StockPlace WAREHOUSE = new StockPlace(2, PlaceType.WAREHOUSE, 3);

    private final AllocationStrategy strategy = new WarehouseFirstStrategy();

    @Test
    void takesWarehouseFirstThenShowroom() {
        Allocation allocation = strategy.allocate(4, List.of(SHOWROOM, WAREHOUSE));
        assertThat(allocation.parts()).containsExactly(new AllocationPart(2, 3), new AllocationPart(1, 1));
        assertThat(allocation.missing()).isZero();
    }

    @Test
    void showroomSampleUntouchedWhenWarehouseIsEnough() {
        assertThat(strategy.allocate(2, List.of(SHOWROOM, WAREHOUSE)).parts())
                .containsExactly(new AllocationPart(2, 2));
    }

    @Test
    void reportsMissingQuantity() {
        Allocation allocation = strategy.allocate(6, List.of(SHOWROOM, WAREHOUSE));
        assertThat(allocation.allocated()).isEqualTo(4);
        assertThat(allocation.missing()).isEqualTo(2);
    }

    @Test
    void ignoresNegativeFreeStock() {
        Allocation allocation = strategy.allocate(1, List.of(new StockPlace(2, PlaceType.WAREHOUSE, -1)));
        assertThat(allocation.parts()).isEmpty();
        assertThat(allocation.missing()).isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource({"3, 0, in_stock", "3, 1, partial", "3, 3, absent"})
    void status(int requested, int missing, String expected) {
        assertThat(AvailabilityChecker.status(requested, missing)).isEqualTo(expected);
    }

    @Test
    void mergesDuplicateItems() {
        List<ItemRequest> merged = ItemRequest.merge(List.of(new ItemRequest(1L, 1), new ItemRequest(2L, 1),
                new ItemRequest(1L, 2)));
        assertThat(merged).containsExactly(new ItemRequest(1L, 3), new ItemRequest(2L, 1));
    }

    @Test
    void checksWholeOrderAndAddsSupplyDate() {
        AvailabilityChecker checker = new AvailabilityChecker(strategy);
        LocalDate today = LocalDate.of(2026, 12, 8);
        AvailabilityReport report = checker.check(List.of(new ItemRequest(1L, 2), new ItemRequest(2L, 1)),
                Map.of(1L, product(1, "a", 100, 1), 2L, product(2, "b", 100, 1)),
                Map.of(1L, List.of(WAREHOUSE)), today);
        assertThat(report.allAvailable()).isFalse();
        assertThat(report.items()).extracting(ItemAvailability::status).containsExactly("in_stock", "absent");
        assertThat(report.items().get(1).expectedDate()).isEqualTo(today.plusDays(14));
        assertThat(report.items().get(0).supplier()).isNull();
    }
}
