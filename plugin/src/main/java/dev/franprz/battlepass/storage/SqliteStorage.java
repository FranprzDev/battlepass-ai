package dev.franprz.battlepass.storage;

import dev.franprz.battlepass.model.PlayerProgress;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * SQLite backend: one row per player per season plus one row per mission.
 *
 * <p>The driver is shaded into the plugin jar, so no external setup is needed. Every call is
 * synchronized on the connection because Bukkit saves from an async thread while joins load on
 * the main thread.</p>
 */
public final class SqliteStorage implements Storage {

    private static final String CREATE_PROGRESS = """
            CREATE TABLE IF NOT EXISTS bp_progress (
                player_uuid TEXT NOT NULL,
                season_id   TEXT NOT NULL,
                xp          INTEGER NOT NULL DEFAULT 0,
                premium     INTEGER NOT NULL DEFAULT 0,
                claimed     TEXT NOT NULL DEFAULT '',
                claimed_premium TEXT NOT NULL DEFAULT '',
                daily_reset TEXT NOT NULL DEFAULT '',
                weekly_reset TEXT NOT NULL DEFAULT '',
                playtime_minutes INTEGER NOT NULL DEFAULT 0,
                updated_at  INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (player_uuid, season_id)
            )""";

    private static final String CREATE_MISSIONS = """
            CREATE TABLE IF NOT EXISTS bp_missions (
                player_uuid TEXT NOT NULL,
                season_id   TEXT NOT NULL,
                mission_id  TEXT NOT NULL,
                progress    INTEGER NOT NULL DEFAULT 0,
                completed   INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (player_uuid, season_id, mission_id)
            )""";

    private final File file;
    private final Logger logger;
    private Connection connection;

    public SqliteStorage(File file, Logger logger) {
        this.file = file;
        this.logger = logger;
    }

    @Override
    public void init() throws Exception {
        File parent = file.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IllegalStateException("could not create " + parent.getAbsolutePath());
        }
        DriverManager.registerDriver(new org.sqlite.JDBC());
        connection = DriverManager.getConnection("jdbc:sqlite:" + file.getAbsolutePath());
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate(CREATE_PROGRESS);
            statement.executeUpdate(CREATE_MISSIONS);
            statement.executeUpdate("PRAGMA journal_mode=WAL");
        }
        migrate();
    }

    /**
     * Brings a database created by an older build up to the current columns.
     *
     * <p>{@code claimed_premium} was added after 0.1.0 shipped; a server that ran the first build
     * keeps its table, so the column has to be added in place instead of assuming a fresh file.</p>
     */
    private void migrate() throws SQLException {
        Set<String> columns = new HashSet<>();
        try (Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("PRAGMA table_info(bp_progress)")) {
            while (rows.next()) {
                columns.add(rows.getString("name"));
            }
        }
        if (!columns.contains("claimed_premium")) {
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate("ALTER TABLE bp_progress ADD COLUMN claimed_premium TEXT NOT NULL DEFAULT ''");
            }
            logger.info("SQLite: added the claimed_premium column to an existing database");
        }
    }

    @Override
    public Map<UUID, Map<String, PlayerProgress>> loadAll() {
        Map<UUID, Map<String, PlayerProgress>> out = new LinkedHashMap<>();
        synchronized (this) {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT player_uuid, season_id, xp, premium, claimed, claimed_premium, daily_reset, weekly_reset, playtime_minutes FROM bp_progress");
                 ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    PlayerProgress progress = readRow(rows);
                    out.computeIfAbsent(progress.uuid(), key -> new LinkedHashMap<>())
                            .put(progress.seasonId(), progress);
                }
            } catch (SQLException ex) {
                logger.log(Level.SEVERE, "Could not read progress from SQLite", ex);
            }
            loadMissionsInto(out);
        }
        return out;
    }

    @Override
    public Map<String, PlayerProgress> load(UUID uuid) {
        Map<String, PlayerProgress> out = new LinkedHashMap<>();
        synchronized (this) {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT player_uuid, season_id, xp, premium, claimed, claimed_premium, daily_reset, weekly_reset, playtime_minutes "
                            + "FROM bp_progress WHERE player_uuid = ?")) {
                statement.setString(1, uuid.toString());
                try (ResultSet rows = statement.executeQuery()) {
                    while (rows.next()) {
                        PlayerProgress progress = readRow(rows);
                        out.put(progress.seasonId(), progress);
                    }
                }
            } catch (SQLException ex) {
                logger.log(Level.SEVERE, "Could not read progress for " + uuid, ex);
            }
            Map<UUID, Map<String, PlayerProgress>> wrapper = new LinkedHashMap<>();
            wrapper.put(uuid, out);
            loadMissionsInto(wrapper);
        }
        return out;
    }

    private void loadMissionsInto(Map<UUID, Map<String, PlayerProgress>> data) {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT player_uuid, season_id, mission_id, progress, completed FROM bp_missions");
             ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                UUID uuid;
                try {
                    uuid = UUID.fromString(rows.getString("player_uuid"));
                } catch (IllegalArgumentException ex) {
                    continue;
                }
                Map<String, PlayerProgress> seasons = data.get(uuid);
                if (seasons == null) {
                    continue;
                }
                PlayerProgress progress = seasons.get(rows.getString("season_id"));
                if (progress == null) {
                    continue;
                }
                PlayerProgress.MissionState state = progress.mission(rows.getString("mission_id"));
                state.restore(rows.getLong("progress"), rows.getInt("completed") == 1);
            }
        } catch (SQLException ex) {
            logger.log(Level.SEVERE, "Could not read mission progress from SQLite", ex);
        }
    }

    private PlayerProgress readRow(ResultSet rows) throws SQLException {
        PlayerProgress progress = new PlayerProgress(
                UUID.fromString(rows.getString("player_uuid")), rows.getString("season_id"));
        progress.setXp(rows.getLong("xp"));
        progress.setPremium(rows.getInt("premium") == 1);
        for (String level : split(rows.getString("claimed"))) {
            try {
                progress.claimedFree().add(Integer.parseInt(level));
            } catch (NumberFormatException ignored) {
                // skip malformed entries instead of failing the whole load
            }
        }
        for (String level : split(rows.getString("claimed_premium"))) {
            try {
                progress.claimedPremium().add(Integer.parseInt(level));
            } catch (NumberFormatException ignored) {
                // skip malformed entries instead of failing the whole load
            }
        }
        progress.setDailyResetKey(rows.getString("daily_reset"));
        progress.setWeeklyResetKey(rows.getString("weekly_reset"));
        progress.addPlaytimeMinutes(rows.getLong("playtime_minutes"));
        progress.markClean();
        return progress;
    }

    @Override
    public synchronized void save(PlayerProgress progress) {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO bp_progress (player_uuid, season_id, xp, premium, claimed, claimed_premium,
                                         daily_reset, weekly_reset, playtime_minutes, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(player_uuid, season_id) DO UPDATE SET
                    xp = excluded.xp,
                    premium = excluded.premium,
                    claimed = excluded.claimed,
                    claimed_premium = excluded.claimed_premium,
                    daily_reset = excluded.daily_reset,
                    weekly_reset = excluded.weekly_reset,
                    playtime_minutes = excluded.playtime_minutes,
                    updated_at = excluded.updated_at
                """)) {
            statement.setString(1, progress.uuid().toString());
            statement.setString(2, progress.seasonId());
            statement.setLong(3, progress.xp());
            statement.setInt(4, progress.premium() ? 1 : 0);
            statement.setString(5, join(progress.claimedFree()));
            statement.setString(6, join(progress.claimedPremium()));
            statement.setString(7, progress.dailyResetKey());
            statement.setString(8, progress.weeklyResetKey());
            statement.setLong(9, progress.playtimeMinutes());
            statement.setLong(10, System.currentTimeMillis());
            statement.executeUpdate();
        } catch (SQLException ex) {
            logger.log(Level.SEVERE, "Could not save progress for " + progress.uuid(), ex);
            return;
        }

        try (PreparedStatement delete = connection.prepareStatement(
                "DELETE FROM bp_missions WHERE player_uuid = ? AND season_id = ?")) {
            delete.setString(1, progress.uuid().toString());
            delete.setString(2, progress.seasonId());
            delete.executeUpdate();
        } catch (SQLException ex) {
            logger.log(Level.SEVERE, "Could not rewrite missions for " + progress.uuid(), ex);
            return;
        }

        if (progress.missions().isEmpty()) {
            return;
        }
        try (PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO bp_missions (player_uuid, season_id, mission_id, progress, completed) VALUES (?, ?, ?, ?, ?)")) {
            for (Map.Entry<String, PlayerProgress.MissionState> entry : progress.missions().entrySet()) {
                insert.setString(1, progress.uuid().toString());
                insert.setString(2, progress.seasonId());
                insert.setString(3, entry.getKey());
                insert.setLong(4, entry.getValue().progress());
                insert.setInt(5, entry.getValue().completed() ? 1 : 0);
                insert.addBatch();
            }
            insert.executeBatch();
        } catch (SQLException ex) {
            logger.log(Level.SEVERE, "Could not save missions for " + progress.uuid(), ex);
        }
    }

    @Override
    public void saveAll(Collection<PlayerProgress> progress) {
        for (PlayerProgress entry : progress) {
            save(entry);
            entry.markClean();
        }
    }

    @Override
    public synchronized void delete(UUID uuid, String seasonId) {
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM bp_progress WHERE player_uuid = ? AND season_id = ?")) {
            statement.setString(1, uuid.toString());
            statement.setString(2, seasonId);
            statement.executeUpdate();
        } catch (SQLException ex) {
            logger.log(Level.SEVERE, "Could not delete progress for " + uuid, ex);
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM bp_missions WHERE player_uuid = ? AND season_id = ?")) {
            statement.setString(1, uuid.toString());
            statement.setString(2, seasonId);
            statement.executeUpdate();
        } catch (SQLException ex) {
            logger.log(Level.SEVERE, "Could not delete missions for " + uuid, ex);
        }
    }

    private static String join(Collection<Integer> values) {
        List<String> parts = new ArrayList<>(values.size());
        for (Integer value : values) {
            parts.add(String.valueOf(value));
        }
        return String.join(",", parts);
    }

    private static List<String> split(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (String part : raw.split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                out.add(trimmed);
            }
        }
        return out;
    }

    @Override
    public String describe() {
        return "sqlite (" + file.getAbsolutePath() + ")";
    }

    @Override
    public synchronized void close() {
        if (connection == null) {
            return;
        }
        try {
            connection.close();
        } catch (SQLException ex) {
            logger.log(Level.WARNING, "Could not close the SQLite connection", ex);
        }
    }
}
