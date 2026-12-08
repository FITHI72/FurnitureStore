package ru.mirea.furniture.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static ru.mirea.furniture.Fixtures.product;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import ru.mirea.furniture.domain.Crew;
import ru.mirea.furniture.pricing.OrderLine;

class DeliveryPlannerTest {

    private static final LocalDate START = LocalDate.of(2026, 12, 10);
    private static final List<Crew> CREWS = List.of(
            new Crew(1, "Бригада №1", 2, BigDecimal.TEN),
            new Crew(2, "Бригада №2", 1, BigDecimal.valueOf(20)));

    private final DeliveryPlanner planner = new DeliveryPlanner();

    private List<DeliverySlot> slots(BigDecimal volume, Map<LoadKey, CrewLoad> loads, int count, int days) {
        return planner.findSlots(volume, START, CREWS, loads, count, days);
    }

    @Test
    void orderVolume() {
        OrderLine line = new OrderLine(product(1, "a", 1, 1, 200, 100, 50, false, 1, 0), 2);
        assertThat(DeliveryPlanner.volumeOf(List.of(line))).isEqualByComparingTo("2.00");
    }

    @Test
    void firstSlotsStartOnStartDay() {
        assertThat(slots(BigDecimal.ONE, Map.of(), 3, 60))
                .extracting(DeliverySlot::date, DeliverySlot::crewId)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(START, 1L),
                        org.assertj.core.groups.Tuple.tuple(START, 2L),
                        org.assertj.core.groups.Tuple.tuple(START.plusDays(1), 1L));
    }

    @Test
    void fullCrewIsSkipped() {
        Map<LoadKey, CrewLoad> loads = Map.of(new LoadKey(START, 1), new CrewLoad(2, BigDecimal.ONE));
        assertThat(slots(BigDecimal.ONE, loads, 1, 60).get(0).crewId()).isEqualTo(2);
    }

    @Test
    void volumeLimitSelectsBiggerCrew() {
        List<DeliverySlot> found = slots(BigDecimal.valueOf(15), Map.of(), 2, 60);
        assertThat(found).allMatch(s -> s.crewId() == 2);
        assertThat(found.get(1).date()).isEqualTo(START.plusDays(1));
    }

    @Test
    void busyDayMovesToNextDay() {
        Map<LoadKey, CrewLoad> loads = Map.of(new LoadKey(START, 1), new CrewLoad(2, BigDecimal.ZERO),
                new LoadKey(START, 2), new CrewLoad(1, BigDecimal.ZERO));
        assertThat(slots(BigDecimal.ONE, loads, 1, 60).get(0).date()).isEqualTo(START.plusDays(1));
        assertThat(planner.crewForDate(BigDecimal.ONE, START, CREWS, loads)).isEmpty();
    }

    @Test
    void tooBigOrderHasNoSlots() {
        assertThat(slots(BigDecimal.valueOf(50), Map.of(), 3, 5)).isEmpty();
    }

    @Test
    void crewLoadAccumulates() {
        CrewLoad load = CrewLoad.EMPTY.plus(BigDecimal.ONE).plus(BigDecimal.TEN);
        assertThat(load.orders()).isEqualTo(2);
        assertThat(load.volume()).isEqualByComparingTo("11");
    }
}
