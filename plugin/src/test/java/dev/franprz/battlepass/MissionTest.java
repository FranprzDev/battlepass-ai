package dev.franprz.battlepass;

import dev.franprz.battlepass.model.Mission;
import dev.franprz.battlepass.model.MissionType;
import dev.franprz.battlepass.model.PlayerProgress;
import dev.franprz.battlepass.model.ResetPeriod;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Mission matching and progress accounting, independent of the server. */
class MissionTest {

    private Mission mission(long amount) {
        return new Mission("daily_mine", "&eStonebreaker", "", MissionType.BLOCK_BREAK,
                ResetPeriod.DAILY, amount, 250, List.of("STONE", "DEEPSLATE"), "");
    }

    @Test
    void targetsNarrowTheMission() {
        Mission stone = mission(10);
        assertTrue(stone.matchesTarget("STONE"));
        assertTrue(stone.matchesTarget("stone"));
        assertTrue(stone.matchesTarget("DEEPSLATE"));
        assertFalse(stone.matchesTarget("DIRT"));
        assertFalse(stone.matchesTarget(null));
    }

    @Test
    void emptyTargetsAcceptEverything() {
        Mission any = new Mission("any", "Any", "", MissionType.BLOCK_BREAK, ResetPeriod.DAILY,
                5, 10, List.of(), "");
        assertTrue(any.matchesTarget("DIRT"));
        assertTrue(any.matchesTarget(null));
    }

    @Test
    void progressStopsAtTheTargetAndCompletesOnce() {
        PlayerProgress progress = new PlayerProgress(UUID.randomUUID(), "season-1");
        PlayerProgress.MissionState state = progress.mission("daily_mine");
        state.add(4, 10);
        assertEquals(4, state.progress());
        assertFalse(state.completed());
        state.add(9, 10);
        assertEquals(10, state.progress(), "progress is capped at the mission amount");
        assertTrue(state.completed());
        state.add(5, 10);
        assertEquals(10, state.progress(), "a completed mission stops counting");
    }

    @Test
    void resetStartsOver() {
        PlayerProgress progress = new PlayerProgress(UUID.randomUUID(), "season-1");
        PlayerProgress.MissionState state = progress.mission("daily_mine");
        state.add(10, 10);
        assertTrue(state.completed());
        state.reset();
        assertEquals(0, state.progress());
        assertFalse(state.completed());
    }

    @Test
    void restoreKeepsStoredValues() {
        PlayerProgress progress = new PlayerProgress(UUID.randomUUID(), "season-1");
        PlayerProgress.MissionState state = progress.mission("weekly_play");
        state.restore(30, false);
        assertEquals(30, state.progress());
        assertFalse(state.completed());
        state.restore(120, true);
        assertEquals(120, state.progress());
        assertTrue(state.completed());
    }

    @Test
    void playtimeMissionsCountMinutes() {
        Mission playtime = new Mission("weekly_playtime_120", "Dedicated", "",
                MissionType.PLAY_TIME, ResetPeriod.WEEKLY, 120, 900, List.of(), "");
        PlayerProgress progress = new PlayerProgress(UUID.randomUUID(), "season-1");
        PlayerProgress.MissionState state = progress.mission(playtime.id());
        for (int minute = 1; minute <= 119; minute++) {
            state.add(1, playtime.amount());
        }
        assertFalse(state.completed(), "119 of 120 minutes is not done");
        state.add(1, playtime.amount());
        assertTrue(state.completed());
    }

    @Test
    void craftMissionsUseTheCraftedItem() {
        Mission craft = new Mission("weekly_craft_50", "Artisan", "", MissionType.CRAFT,
                ResetPeriod.WEEKLY, 50, 700, List.of(), "");
        assertTrue(craft.matchesTarget("CRAFTING_TABLE"));
        PlayerProgress progress = new PlayerProgress(UUID.randomUUID(), "season-1");
        progress.mission(craft.id()).add(50, craft.amount());
        assertTrue(progress.mission(craft.id()).completed());
    }
}
