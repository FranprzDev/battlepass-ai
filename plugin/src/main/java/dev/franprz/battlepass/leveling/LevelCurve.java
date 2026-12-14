package dev.franprz.battlepass.leveling;

/**
 * Turns XP totals into levels.
 *
 * <p>Level 1 is the starting level. {@code xpForLevel(n)} is the XP needed to go from level
 * {@code n} to {@code n + 1}. Exponential: {@code base * growth^(n-1)}. Linear:
 * {@code base + increment * (n-1)}.</p>
 */
public final class LevelCurve {

    private final String formula;
    private final long baseXp;
    private final double growth;
    private final long linearIncrement;
    private final int maxLevel;

    public LevelCurve(String formula, long baseXp, double growth, long linearIncrement, int maxLevel) {
        this.formula = formula;
        this.baseXp = Math.max(1L, baseXp);
        this.growth = Math.max(1.0D, growth);
        this.linearIncrement = Math.max(0L, linearIncrement);
        this.maxLevel = Math.max(2, maxLevel);
    }

    public int maxLevel() {
        return maxLevel;
    }

    public boolean isLinear() {
        return "linear".equalsIgnoreCase(formula);
    }

    /** XP needed to advance from {@code level} to {@code level + 1}. Zero at max level. */
    public long xpForLevel(int level) {
        if (level >= maxLevel) {
            return 0L;
        }
        if (isLinear()) {
            return baseXp + linearIncrement * (level - 1L);
        }
        return Math.round(baseXp * Math.pow(growth, level - 1));
    }

    /** Total XP needed to reach {@code level}. Level 1 costs nothing. */
    public long totalXpForLevel(int level) {
        int target = Math.max(1, Math.min(level, maxLevel));
        long total = 0L;
        for (int current = 1; current < target; current++) {
            total += xpForLevel(current);
        }
        return total;
    }

    /** The level a player with {@code totalXp} is on, capped at {@link #maxLevel()}. */
    public int levelForXp(long totalXp) {
        if (totalXp <= 0L) {
            return 1;
        }
        long remaining = totalXp;
        int level = 1;
        while (level < maxLevel) {
            long needed = xpForLevel(level);
            if (remaining < needed) {
                break;
            }
            remaining -= needed;
            level++;
        }
        return level;
    }

    /** XP earned inside the current level. */
    public long xpIntoLevel(long totalXp) {
        long remaining = Math.max(0L, totalXp);
        int level = 1;
        while (level < maxLevel) {
            long needed = xpForLevel(level);
            if (remaining < needed) {
                break;
            }
            remaining -= needed;
            level++;
        }
        return remaining;
    }

    /** XP still needed for the next level, or 0 at max level. */
    public long xpToNextLevel(long totalXp) {
        int level = levelForXp(totalXp);
        if (level >= maxLevel) {
            return 0L;
        }
        return xpForLevel(level) - xpIntoLevel(totalXp);
    }

    /** Total XP required to reach the next level, or 0 at max level. */
    public long levelSize(long totalXp) {
        int level = levelForXp(totalXp);
        return level >= maxLevel ? 0L : xpForLevel(level);
    }
}
