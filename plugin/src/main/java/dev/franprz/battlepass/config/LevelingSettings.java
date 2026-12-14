package dev.franprz.battlepass.config;

import dev.franprz.battlepass.leveling.LevelCurve;

/** Level curve settings: shared by {@code config.yml} and optionally overridden per season. */
public final class LevelingSettings {

    public static final String FORMULA_EXPONENTIAL = "exponential";
    public static final String FORMULA_LINEAR = "linear";

    private final String formula;
    private final long baseXp;
    private final double growth;
    private final long linearIncrement;
    private final int maxLevel;

    public LevelingSettings(String formula, long baseXp, double growth, long linearIncrement, int maxLevel) {
        this.formula = formula;
        this.baseXp = baseXp;
        this.growth = growth;
        this.linearIncrement = linearIncrement;
        this.maxLevel = maxLevel;
    }

    public static LevelingSettings defaults() {
        return new LevelingSettings(FORMULA_EXPONENTIAL, 1000L, 1.15D, 750L, 50);
    }

    public String formula() {
        return formula;
    }

    public long baseXp() {
        return baseXp;
    }

    public double growth() {
        return growth;
    }

    public long linearIncrement() {
        return linearIncrement;
    }

    public int maxLevel() {
        return maxLevel;
    }

    public LevelCurve toCurve() {
        return new LevelCurve(formula, baseXp, growth, linearIncrement, maxLevel);
    }

    public void validate(ValidationResult result, String path) {
        if (!FORMULA_EXPONENTIAL.equals(formula) && !FORMULA_LINEAR.equals(formula)) {
            result.error(path + ".formula", "must be 'exponential' or 'linear', got '" + formula + "'");
        }
        if (baseXp <= 0) {
            result.error(path + ".base-xp", "must be greater than 0");
        }
        if (growth < 1.0D) {
            result.error(path + ".growth", "must be 1.0 or higher (each level must cost at least as much as the last)");
        }
        if (linearIncrement < 0) {
            result.error(path + ".linear-increment", "must be 0 or higher");
        }
        if (maxLevel < 2) {
            result.error(path + ".max-level", "must be at least 2");
        }
        if (maxLevel > 500) {
            result.warning(path + ".max-level", "levels above 500 are allowed but make the GUI very long");
        }
    }
}
