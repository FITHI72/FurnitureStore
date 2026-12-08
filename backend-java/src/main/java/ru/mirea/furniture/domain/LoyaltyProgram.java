package ru.mirea.furniture.domain;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** Программа лояльности: определяет текущий и следующий уровень по сумме покупок. */
public class LoyaltyProgram {

    private final List<LoyaltyLevel> levels;

    public LoyaltyProgram(List<LoyaltyLevel> levels) {
        this.levels = levels.stream().sorted(Comparator.comparing(LoyaltyLevel::minTotal)).toList();
    }

    public Optional<LoyaltyLevel> currentLevel(BigDecimal totalSpent) {
        LoyaltyLevel current = null;
        for (LoyaltyLevel level : levels) {
            if (totalSpent.compareTo(level.minTotal()) >= 0) {
                current = level;
            }
        }
        return Optional.ofNullable(current);
    }

    public Optional<LoyaltyLevel> nextLevel(BigDecimal totalSpent) {
        return levels.stream().filter(level -> totalSpent.compareTo(level.minTotal()) < 0).findFirst();
    }
}
