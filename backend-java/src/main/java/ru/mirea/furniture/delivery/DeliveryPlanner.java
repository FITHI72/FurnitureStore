package ru.mirea.furniture.delivery;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;
import ru.mirea.furniture.domain.Crew;
import ru.mirea.furniture.pricing.OrderLine;

/**
 * Подбор ближайшей даты и бригады доставки. Дни перебираются по возрастанию,
 * бригады — по номеру; сложность O(d · c).
 */
@Component
public class DeliveryPlanner {

    public static final int MIN_LEAD_DAYS = 2;
    public static final int MAX_SEARCH_DAYS = 60;

    public static BigDecimal volumeOf(List<OrderLine> lines) {
        BigDecimal volume = lines.stream()
                .map(line -> line.product().volumeM3().multiply(BigDecimal.valueOf(line.quantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return volume.setScale(2, RoundingMode.HALF_UP);
    }

    public List<DeliverySlot> findSlots(BigDecimal volume, LocalDate start, List<Crew> crews,
                                        Map<LoadKey, CrewLoad> loads, int count, int maxDays) {
        List<Crew> ordered = crews.stream().sorted(Comparator.comparingLong(Crew::id)).toList();
        List<DeliverySlot> slots = new ArrayList<>();
        for (int offset = 0; offset < maxDays; offset++) {
            LocalDate day = start.plusDays(offset);
            for (Crew crew : ordered) {
                CrewLoad load = loads.getOrDefault(new LoadKey(day, crew.id()), CrewLoad.EMPTY);
                if (crew.canTake(load, volume)) {
                    slots.add(new DeliverySlot(day, crew.id(), crew.name(), crew.maxOrdersPerDay() - load.orders(),
                            crew.maxVolumeM3().subtract(load.volume())));
                    if (slots.size() == count) {
                        return slots;
                    }
                }
            }
        }
        return slots;
    }

    /** Первая бригада, свободная в указанный день. */
    public Optional<DeliverySlot> crewForDate(BigDecimal volume, LocalDate day, List<Crew> crews,
                                              Map<LoadKey, CrewLoad> loads) {
        return findSlots(volume, day, crews, loads, 1, 1).stream().findFirst();
    }
}
