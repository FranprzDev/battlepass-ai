package dev.franprz.battlepass;

import dev.franprz.battlepass.model.PlayerProgress;
import dev.franprz.battlepass.storage.SqliteStorage;
import dev.franprz.battlepass.storage.YamlStorage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Round-trips progress through both storage backends. */
class StorageTest {

    private static final Logger LOGGER = Logger.getLogger("BattlePassTest");

    @TempDir
    Path tempDir;

    private PlayerProgress sample(UUID uuid, String season) {
        PlayerProgress progress = new PlayerProgress(uuid, season);
        progress.setXp(1234);
        progress.setPremium(true);
        progress.claimedFree().add(2);
        progress.claimedFree().add(3);
        progress.claimedPremium().add(2);
        progress.setDailyResetKey("2026-12-14");
        progress.setWeeklyResetKey("2026-W50");
        progress.addPlaytimeMinutes(90);
        progress.mission("daily_mine_64").add(64, 64);
        progress.mission("weekly_playtime_120").add(30, 120);
        return progress;
    }

    @Test
    void sqliteRoundTripsEverything() throws Exception {
        File file = tempDir.resolve("battlepass.db").toFile();
        UUID uuid = UUID.randomUUID();
        try (SqliteStorage storage = new SqliteStorage(file, LOGGER)) {
            storage.init();
            storage.save(sample(uuid, "season-1"));

            Map<String, PlayerProgress> loaded = storage.load(uuid);
            PlayerProgress progress = loaded.get("season-1");
            assertTrue(progress != null, "season-1 should load back");
            assertEquals(1234, progress.xp());
            assertTrue(progress.premium());
            assertTrue(progress.claimedFree().containsAll(List.of(2, 3)));
            assertTrue(progress.claimedPremium().contains(2));
            assertEquals("2026-12-14", progress.dailyResetKey());
            assertEquals("2026-W50", progress.weeklyResetKey());
            assertEquals(90, progress.playtimeMinutes());
            assertTrue(progress.mission("daily_mine_64").completed());
            assertEquals(30, progress.mission("weekly_playtime_120").progress());
            assertFalse(progress.mission("weekly_playtime_120").completed());

            storage.save(progress);
            assertEquals(1, storage.loadAll().size());

            storage.delete(uuid, "season-1");
            assertTrue(storage.load(uuid).isEmpty());
        }
    }

    @Test
    void sqliteKeepsSeasonsApart() throws Exception {
        File file = tempDir.resolve("seasons.db").toFile();
        UUID uuid = UUID.randomUUID();
        try (SqliteStorage storage = new SqliteStorage(file, LOGGER)) {
            storage.init();
            storage.save(sample(uuid, "season-1"));
            PlayerProgress second = new PlayerProgress(uuid, "season-2");
            second.setXp(50);
            storage.save(second);

            Map<String, PlayerProgress> loaded = storage.load(uuid);
            assertEquals(2, loaded.size());
            assertEquals(1234, loaded.get("season-1").xp());
            assertEquals(50, loaded.get("season-2").xp());
        }
    }

    @Test
    void yamlRoundTripsEverything() {
        UUID uuid = UUID.randomUUID();
        YamlStorage storage = new YamlStorage(tempDir.toFile(), LOGGER);
        storage.init();
        storage.save(sample(uuid, "season-1"));

        PlayerProgress progress = storage.load(uuid).get("season-1");
        assertTrue(progress != null, "season-1 should load back");
        assertEquals(1234, progress.xp());
        assertTrue(progress.premium());
        assertEquals(2, progress.claimedFree().size());
        assertEquals("2026-W50", progress.weeklyResetKey());
        assertTrue(progress.mission("daily_mine_64").completed());
        assertTrue(new File(tempDir.toFile(), "playerdata/" + uuid + ".yml").exists());
    }
}
