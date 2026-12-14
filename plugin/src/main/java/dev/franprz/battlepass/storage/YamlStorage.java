package dev.franprz.battlepass.storage;

import dev.franprz.battlepass.model.PlayerProgress;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * One YAML file per player: {@code playerdata/<uuid>.yml}.
 *
 * <p>Writes go to a temporary file and are then moved into place, so a crash mid-save cannot
 * leave a half written file behind.</p>
 */
public final class YamlStorage implements Storage {

    private final File directory;
    private final Logger logger;

    public YamlStorage(File dataFolder, Logger logger) {
        this.directory = new File(dataFolder, "playerdata");
        this.logger = logger;
    }

    @Override
    public void init() {
        if (!directory.exists() && !directory.mkdirs()) {
            throw new IllegalStateException("could not create " + directory.getAbsolutePath());
        }
    }

    @Override
    public Map<UUID, Map<String, PlayerProgress>> loadAll() {
        Map<UUID, Map<String, PlayerProgress>> out = new HashMap<>();
        File[] files = directory.listFiles((dir, name) -> name.endsWith(".yml"));
        if (files == null) {
            return out;
        }
        for (File file : files) {
            String name = file.getName().substring(0, file.getName().length() - 4);
            try {
                UUID uuid = UUID.fromString(name);
                Map<String, PlayerProgress> seasons = read(file, uuid);
                if (!seasons.isEmpty()) {
                    out.put(uuid, seasons);
                }
            } catch (IllegalArgumentException ex) {
                logger.warning("Skipping playerdata file with a non-UUID name: " + file.getName());
            }
        }
        return out;
    }

    @Override
    public Map<String, PlayerProgress> load(UUID uuid) {
        File file = fileFor(uuid);
        if (!file.exists()) {
            return Map.of();
        }
        return read(file, uuid);
    }

    private Map<String, PlayerProgress> read(File file, UUID uuid) {
        Map<String, PlayerProgress> out = new LinkedHashMap<>();
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection seasons = yaml.getConfigurationSection("seasons");
        if (seasons == null) {
            return out;
        }
        for (String seasonId : seasons.getKeys(false)) {
            ConfigurationSection section = seasons.getConfigurationSection(seasonId);
            if (section == null) {
                continue;
            }
            PlayerProgress progress = new PlayerProgress(uuid, seasonId);
            progress.setXp(section.getLong("xp", 0L));
            progress.setPremium(section.getBoolean("premium", false));
            for (int level : section.getIntegerList("claimed-free")) {
                progress.claimedFree().add(level);
            }
            for (int level : section.getIntegerList("claimed-premium")) {
                progress.claimedPremium().add(level);
            }
            progress.setDailyResetKey(section.getString("daily-reset", ""));
            progress.setWeeklyResetKey(section.getString("weekly-reset", ""));
            progress.addPlaytimeMinutes(section.getLong("playtime-minutes", 0L));
            ConfigurationSection missions = section.getConfigurationSection("missions");
            if (missions != null) {
                for (String missionId : missions.getKeys(false)) {
                    ConfigurationSection mission = missions.getConfigurationSection(missionId);
                    if (mission == null) {
                        continue;
                    }
                    PlayerProgress.MissionState state = progress.mission(missionId);
                    state.restore(mission.getLong("progress", 0L), mission.getBoolean("completed", false));
                }
            }
            progress.markClean();
            out.put(seasonId, progress);
        }
        return out;
    }

    @Override
    public void save(PlayerProgress progress) {
        File file = fileFor(progress.uuid());
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        String base = "seasons." + progress.seasonId() + ".";
        yaml.set(base + "xp", progress.xp());
        yaml.set(base + "premium", progress.premium());
        yaml.set(base + "claimed-free", new ArrayList<>(progress.claimedFree()));
        yaml.set(base + "claimed-premium", new ArrayList<>(progress.claimedPremium()));
        yaml.set(base + "daily-reset", progress.dailyResetKey());
        yaml.set(base + "weekly-reset", progress.weeklyResetKey());
        yaml.set(base + "playtime-minutes", progress.playtimeMinutes());
        yaml.set(base + "missions", null);
        for (Map.Entry<String, PlayerProgress.MissionState> entry : progress.missions().entrySet()) {
            String missionBase = base + "missions." + entry.getKey() + ".";
            yaml.set(missionBase + "progress", entry.getValue().progress());
            yaml.set(missionBase + "completed", entry.getValue().completed());
        }
        write(file, yaml.saveToString());
    }

    private void write(File file, String content) {
        try {
            Path target = file.toPath();
            Path temp = target.resolveSibling(file.getName() + ".tmp");
            Files.writeString(temp, content, StandardCharsets.UTF_8);
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicFailed) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            logger.log(Level.SEVERE, "Could not save " + file.getName(), ex);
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
    public void delete(UUID uuid, String seasonId) {
        File file = fileFor(uuid);
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        yaml.set("seasons." + seasonId, null);
        write(file, yaml.saveToString());
    }

    private File fileFor(UUID uuid) {
        return new File(directory, uuid + ".yml");
    }

    @Override
    public String describe() {
        return "yaml (" + directory.getAbsolutePath() + ")";
    }

    @Override
    public void close() {
        // nothing to close
    }
}
