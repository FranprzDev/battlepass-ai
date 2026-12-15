package dev.franprz.battlepass;

import dev.franprz.battlepass.model.PlayerProgress;
import dev.franprz.battlepass.storage.SqliteStorage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A database written by the first build must keep working after the schema grows. */
class SqliteMigrationTest {

    private static final Logger LOGGER = Logger.getLogger("BattlePassMigrationTest");

    @TempDir
    Path tempDir;

    @Test
    void addsThePremiumColumnToAnOldDatabase() throws Exception {
        File file = tempDir.resolve("old.db").toFile();
        DriverManager.registerDriver(new org.sqlite.JDBC());
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file.getAbsolutePath());
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TABLE bp_progress (
                        player_uuid TEXT NOT NULL,
                        season_id   TEXT NOT NULL,
                        xp          INTEGER NOT NULL DEFAULT 0,
                        premium     INTEGER NOT NULL DEFAULT 0,
                        claimed     TEXT NOT NULL DEFAULT '',
                        daily_reset TEXT NOT NULL DEFAULT '',
                        weekly_reset TEXT NOT NULL DEFAULT '',
                        playtime_minutes INTEGER NOT NULL DEFAULT 0,
                        updated_at  INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY (player_uuid, season_id)
                    )""");
        }

        UUID uuid = UUID.randomUUID();
        try (SqliteStorage storage = new SqliteStorage(file, LOGGER)) {
            storage.init();
            PlayerProgress progress = new PlayerProgress(uuid, "season-1");
            progress.setXp(777);
            progress.claimedPremium().add(4);
            storage.save(progress);

            PlayerProgress loaded = storage.load(uuid).get("season-1");
            assertTrue(loaded != null, "progress should survive the migration");
            assertEquals(777, loaded.xp());
            assertTrue(loaded.claimedPremium().contains(4));
        }
    }
}
