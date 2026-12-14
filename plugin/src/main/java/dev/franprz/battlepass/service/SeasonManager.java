package dev.franprz.battlepass.service;

import dev.franprz.battlepass.BattlePassPlugin;
import dev.franprz.battlepass.config.ParseResult;
import dev.franprz.battlepass.config.PluginSettings;
import dev.franprz.battlepass.config.SeasonParser;
import dev.franprz.battlepass.config.ValidationResult;
import dev.franprz.battlepass.model.Season;
import dev.franprz.battlepass.util.YamlMaps;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Loads every season file, keeps the active one, and writes new season files.
 *
 * <p>Season files are plain YAML under {@code plugins/BattlePass/seasons/}. The MCP server edits
 * the same files, so a reload after an AI change picks the change up without a restart.</p>
 */
public final class SeasonManager {

    private final BattlePassPlugin plugin;
    private final Map<String, Season> seasons = new LinkedHashMap<>();
    private Season active;
    private File directory;
    private ValidationResult validation = new ValidationResult();

    public SeasonManager(BattlePassPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Reads every season file. Returns false when the active season could not be loaded, in which
     * case the caller keeps whatever was loaded before.
     */
    public boolean reload(PluginSettings settings) {
        this.directory = new File(plugin.getDataFolder(), settings.seasonDirectory());
        if (!directory.exists() && !directory.mkdirs()) {
            plugin.getLogger().severe("Could not create the season directory " + directory.getAbsolutePath());
            return false;
        }
        File[] files = directory.listFiles((dir, name) -> name.endsWith(".yml"));
        if (files == null || files.length == 0) {
            plugin.saveResource("seasons/season-1.yml", false);
            files = directory.listFiles((dir, name) -> name.endsWith(".yml"));
        }

        ValidationResult collected = new ValidationResult();
        Map<String, Season> loaded = new LinkedHashMap<>();
        if (files != null) {
            for (File file : files) {
                YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
                ParseResult<Season> result = SeasonParser.parse(YamlMaps.toMap(yaml), settings.leveling());
                if (result.validation().hasErrors()) {
                    plugin.getLogger().warning("Season file " + file.getName() + " has errors and was skipped:");
                    result.validation().errors().forEach(issue -> plugin.getLogger().warning("  - " + issue));
                } else {
                    result.validation().warnings().forEach(issue ->
                            plugin.getLogger().warning("Season " + file.getName() + ": " + issue));
                    Season season = result.value();
                    if (!season.id().equals(stripExtension(file.getName()))) {
                        plugin.getLogger().warning("Season file " + file.getName() + " declares id '" + season.id()
                                + "'; the id field wins.");
                    }
                    loaded.put(season.id(), season);
                }
                collected.addAll(result.validation());
            }
        }

        if (loaded.isEmpty()) {
            plugin.getLogger().severe("No usable season file found in " + directory.getAbsolutePath());
            this.validation = collected;
            return false;
        }

        Season candidate = loaded.get(settings.activeSeason());
        if (candidate == null) {
            if (settings.autoCreateSeason()) {
                plugin.getLogger().warning("Active season '" + settings.activeSeason()
                        + "' not found; creating it from the template.");
                candidate = writeTemplate(settings.activeSeason(), settings.activeSeason());
                if (candidate != null) {
                    loaded.put(candidate.id(), candidate);
                }
            }
            if (candidate == null) {
                candidate = loaded.values().iterator().next();
                plugin.getLogger().warning("Falling back to season '" + candidate.id() + "'.");
            }
        }

        this.seasons.clear();
        this.seasons.putAll(loaded);
        this.active = candidate;
        this.validation = collected;
        return true;
    }

    /** Creates {@code seasons/<id>.yml} from the starter template. Returns null when it exists. */
    public Season createSeason(String id, String name, PluginSettings settings) {
        if (!SeasonParser.ID_PATTERN.matcher(id).matches()) {
            throw new IllegalArgumentException("season id must match [a-z0-9][a-z0-9_-]{0,63}");
        }
        File file = new File(directory, id + ".yml");
        if (file.exists()) {
            return null;
        }
        Season created = writeTemplate(id, name);
        if (created != null) {
            seasons.put(id, created);
            if (active == null) {
                active = created;
            }
        }
        return created;
    }

    private Season writeTemplate(String id, String name) {
        File file = new File(directory, id + ".yml");
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("id", id);
        yaml.set("name", name == null || name.isBlank() ? id : name);
        yaml.set("description", "Created by BattlePass. Edit missions and rewards in this file or through the MCP server.");
        yaml.set("starts", Instant.now().truncatedTo(ChronoUnit.SECONDS).toString());
        yaml.set("ends", Instant.now().plus(60, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS).toString());
        yaml.set("missions", starterMissions());
        yaml.set("rewards.free.2", List.of(
                Map.of("type", "ITEM", "material", "DIAMOND", "amount", 3),
                Map.of("type", "COMMAND", "command", "give {player} golden_apple 1", "as", "CONSOLE")));
        yaml.set("rewards.free.5", List.of(Map.of("type", "ITEM", "material", "NETHERITE_INGOT", "amount", 1)));
        yaml.set("rewards.premium.2", List.of(Map.of("type", "MONEY", "amount", 500)));
        yaml.set("rewards.premium.5", List.of(
                Map.of("type", "PERMISSION", "permission", "battlepass.cosmetic.season", "duration-days", 30),
                Map.of("type", "ITEM", "material", "ELYTRA", "amount", 1)));
        try {
            yaml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("Could not write " + file.getName() + ": " + ex.getMessage());
            return null;
        }
        ParseResult<Season> parsed = SeasonParser.parse(YamlMaps.toMap(yaml), plugin.settings().leveling());
        if (parsed.validation().hasErrors()) {
            plugin.getLogger().severe("Generated season file is invalid: " + parsed.validation().describe());
            return null;
        }
        return parsed.value();
    }

    private static List<Map<String, Object>> starterMissions() {
        List<Map<String, Object>> missions = new ArrayList<>();
        missions.add(new LinkedHashMap<>(Map.of(
                "id", "daily_mine_64",
                "name", "&eStonebreaker",
                "description", "Mine 64 stone blocks",
                "type", "BLOCK_BREAK",
                "reset", "DAILY",
                "amount", 64,
                "xp", 250,
                "targets", List.of("STONE", "COBBLESTONE", "DEEPSLATE"))));
        missions.add(new LinkedHashMap<>(Map.of(
                "id", "daily_hunt_15",
                "name", "&cMonster Hunter",
                "description", "Kill 15 hostile mobs",
                "type", "MOB_KILL",
                "reset", "DAILY",
                "amount", 15,
                "xp", 200)));
        missions.add(new LinkedHashMap<>(Map.of(
                "id", "weekly_playtime_120",
                "name", "&bDedicated",
                "description", "Play for 2 hours",
                "type", "PLAY_TIME",
                "reset", "WEEKLY",
                "amount", 120,
                "xp", 900)));
        return missions;
    }

    private static String stripExtension(String name) {
        return name.endsWith(".yml") ? name.substring(0, name.length() - 4) : name;
    }

    public Season active() {
        return active;
    }

    public Map<String, Season> seasons() {
        return Map.copyOf(seasons);
    }

    public Season season(String id) {
        return seasons.get(id);
    }

    public ValidationResult validation() {
        return validation;
    }

    /** Switches the active season in memory and persists the choice to {@code config.yml}. */
    public boolean setActive(String id) {
        Season season = seasons.get(id);
        if (season == null) {
            return false;
        }
        this.active = season;
        plugin.updateActiveSeasonInConfig(id);
        return true;
    }

    public File directory() {
        return directory;
    }
}
