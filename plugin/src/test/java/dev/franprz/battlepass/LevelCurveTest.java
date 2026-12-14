package dev.franprz.battlepass;

import dev.franprz.battlepass.leveling.LevelCurve;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LevelCurveTest {

    private final LevelCurve exponential = new LevelCurve("exponential", 1000, 1.15, 750, 50);
    private final LevelCurve linear = new LevelCurve("linear", 1000, 1.15, 500, 10);

    @Test
    void levelOneStartsAtZeroXp() {
        assertEquals(1, exponential.levelForXp(0));
        assertEquals(0, exponential.xpIntoLevel(0));
        assertEquals(1000, exponential.xpToNextLevel(0));
    }

    @Test
    void exponentialStepsGrow() {
        assertEquals(1000, exponential.xpForLevel(1));
        assertEquals(1150, exponential.xpForLevel(2));
        assertEquals(1322, exponential.xpForLevel(3));
        assertEquals(2150, exponential.totalXpForLevel(3));
    }

    @Test
    void linearStepsAreConstant() {
        assertEquals(1000, linear.xpForLevel(1));
        assertEquals(1500, linear.xpForLevel(2));
        assertEquals(2000, linear.xpForLevel(3));
        assertEquals(2500, linear.totalXpForLevel(3));
    }

    @Test
    void levelBoundariesMatchTotals() {
        for (int level = 1; level <= 50; level++) {
            long total = exponential.totalXpForLevel(level);
            assertEquals(level, exponential.levelForXp(total), "level at exactly its threshold");
            if (level < 50) {
                assertEquals(level, exponential.levelForXp(total + 1));
                assertEquals(level, exponential.levelForXp(exponential.totalXpForLevel(level + 1) - 1));
            }
        }
    }

    @Test
    void maxLevelCapsProgress() {
        long huge = exponential.totalXpForLevel(50) + 10_000_000L;
        assertEquals(50, exponential.levelForXp(huge));
        assertEquals(0, exponential.xpToNextLevel(huge));
        assertEquals(0, exponential.levelSize(huge));
    }

    @Test
    void progressInsideLevelAddsUp() {
        long total = exponential.totalXpForLevel(7) + 321;
        assertEquals(7, exponential.levelForXp(total));
        assertEquals(321, exponential.xpIntoLevel(total));
        assertEquals(exponential.xpForLevel(7) - 321, exponential.xpToNextLevel(total));
        assertTrue(exponential.xpToNextLevel(total) > 0);
    }
}
