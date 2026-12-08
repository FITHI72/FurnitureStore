package ru.mirea.furniture.pricing;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import ru.mirea.furniture.common.Money;

/** Стоимость сборки: процент от товаров, требующих сборки, но не меньше минимальной суммы. */
public class AssemblyPolicy {

    public static final AssemblyPolicy STANDARD = new AssemblyPolicy(new BigDecimal("0.10"), BigDecimal.valueOf(1000));

    private final BigDecimal rate;
    private final BigDecimal minimum;

    public AssemblyPolicy(BigDecimal rate, BigDecimal minimum) {
        this.rate = rate;
        this.minimum = minimum;
    }

    public BigDecimal cost(List<OrderLine> lines) {
        BigDecimal base = lines.stream()
                .filter(line -> line.product().needsAssembly())
                .map(OrderLine::sum)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (base.signum() == 0) {
            return Money.ZERO;
        }
        BigDecimal byRate = base.multiply(rate).setScale(0, RoundingMode.HALF_UP);
        return Money.of(byRate.max(minimum));
    }
}
