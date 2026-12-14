package dev.franprz.battlepass.config;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Parses {@code config.yml} into {@link PluginSettings} and reports what is wrong with it. */
public final class SettingsParser {

    public static final List<String> ACTION_KEYS = List.of(
            "block-break", "block-place", "mob-kill", "fish-catch", "craft", "smelt", "playtime");

    private SettingsParser() {
    }

    public static ParseResult<PluginSettings> parse(Map<String, Object> root) {
        ValidationResult validation = new ValidationResult();
        if (root == null || root.isEmpty()) {
            validation.error("", "config.yml is empty");
            return new ParseResult<>(null, validation);
        }

        Map<String, Object> storage = MapAccess.section(root, "storage");
        String storageRaw = MapAccess.string(storage, "type", "yaml").trim().toLowerCase(Locale.ROOT);
        PluginSettings.StorageType storageType;
        if (storageRaw.equals("sqlite")) {
            storageType = PluginSettings.StorageType.SQLITE;
        } else if (storageRaw.equals("yaml")) {
            storageType = PluginSettings.StorageType.YAML;
        } else {
            validation.error("storage.type", "must be 'yaml' or 'sqlite', got '" + storageRaw + "'");
            storageType = PluginSettings.StorageType.YAML;
        }
        String sqliteFile = MapAccess.string(storage, "sqlite-file", "battlepass.db");
        int saveInterval = (int) MapAccess.longValue(storage, "save-interval-seconds", 300L);
        if (saveInterval < 30) {
            validation.error("storage.save-interval-seconds", "must be at least 30 seconds");
        }

        Map<String, Object> season = MapAccess.section(root, "season");
        String activeSeason = MapAccess.string(season, "active", "season-1");
        String seasonDirectory = MapAccess.string(season, "directory", "seasons");
        boolean autoCreate = MapAccess.bool(season, "auto-create-if-missing", true);
        if (!activeSeason.matches("[a-z0-9][a-z0-9_-]{0,63}")) {
            validation.error("season.active", "must match [a-z0-9][a-z0-9_-]{0,63}");
        }

        Map<String, Object> levelingMap = MapAccess.section(root, "leveling");
        LevelingSettings leveling = parseLeveling(levelingMap, LevelingSettings.defaults(), validation, "leveling");

        Map<String, Object> xp = MapAccess.section(root, "xp");
        Map<String, Object> actionsMap = MapAccess.section(xp, "actions");
        Map<String, ActionXp> actions = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : actionsMap.entrySet()) {
            String key = entry.getKey();
            if (!ACTION_KEYS.contains(key)) {
                validation.warning("xp.actions." + key,
                        "unknown action, ignored (known: " + String.join(", ", ACTION_KEYS) + ")");
                continue;
            }
            actions.put(key, parseAction(key, MapAccess.section(actionsMap, key), validation));
        }
        for (String key : ACTION_KEYS) {
            if (!actions.containsKey(key)) {
                actions.put(key, parseAction(key, Map.of(), validation));
            }
        }

        Map<String, Object> multipliers = MapAccess.section(xp, "multipliers");
        double globalMultiplier = MapAccess.doubleValue(multipliers, "global", 1.0D);
        if (globalMultiplier <= 0) {
            validation.error("xp.multipliers.global", "must be greater than 0");
        }
        Map<String, Double> permissionMultipliers = MapAccess.doubleMap(multipliers, "permissions");
        for (Map.Entry<String, Double> entry : permissionMultipliers.entrySet()) {
            if (entry.getValue() <= 0) {
                validation.error("xp.multipliers.permissions." + entry.getKey(), "must be greater than 0");
            }
        }

        Map<String, Object> premium = MapAccess.section(root, "premium");
        boolean premiumRequirePermission = MapAccess.bool(premium, "require-permission", false);
        String premiumPermission = MapAccess.string(premium, "permission", "battlepass.premium");

        Map<String, Object> gui = MapAccess.section(root, "gui");
        String guiTitle = MapAccess.string(gui, "title", "&8Battle Pass &7- {season}");
        int guiRows = (int) MapAccess.longValue(gui, "rows", 6L);
        if (guiRows < 1 || guiRows > 6) {
            validation.error("gui.rows", "must be between 1 and 6");
            guiRows = 6;
        }
        String fillMaterial = MapAccess.string(gui, "fill-material", "GRAY_STAINED_GLASS_PANE");

        Map<String, Object> claim = MapAccess.section(root, "claim");
        boolean broadcast = MapAccess.bool(claim, "broadcast", false);

        Map<String, String> messages = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : MapAccess.section(root, "messages").entrySet()) {
            messages.put(entry.getKey(), String.valueOf(entry.getValue()));
        }

        PluginSettings settings = new PluginSettings(storageType, sqliteFile, saveInterval, activeSeason,
                seasonDirectory, autoCreate, leveling, actions, globalMultiplier, permissionMultipliers,
                premiumRequirePermission, premiumPermission, guiTitle, guiRows, fillMaterial, broadcast, messages);
        return new ParseResult<>(settings, validation);
    }

    private static ActionXp parseAction(String key, Map<String, Object> section, ValidationResult validation) {
        boolean enabled = MapAccess.bool(section, "enabled", defaultEnabled(key));
        double xp = MapAccess.doubleValue(section, "xp", defaultXp(key));
        double xpPerMinute = MapAccess.doubleValue(section, "xp-per-minute", defaultXpPerMinute(key));
        int cooldown = (int) MapAccess.longValue(section, "cooldown-seconds", 0L);
        List<String> targets = MapAccess.stringList(section, "targets");
        boolean hostileOnly = MapAccess.bool(section, "hostile-only", "mob-kill".equals(key));

        if (xp < 0) {
            validation.error("xp.actions." + key + ".xp", "must be 0 or higher");
        }
        if (xpPerMinute < 0) {
            validation.error("xp.actions." + key + ".xp-per-minute", "must be 0 or higher");
        }
        if (cooldown < 0) {
            validation.error("xp.actions." + key + ".cooldown-seconds", "must be 0 or higher");
        }
        return new ActionXp(key, enabled, xp, xpPerMinute, cooldown, targets, hostileOnly);
    }

    private static boolean defaultEnabled(String key) {
        return switch (key) {
            case "block-break", "mob-kill", "fish-catch", "craft", "playtime" -> true;
            default -> false;
        };
    }

    private static double defaultXp(String key) {
        return switch (key) {
            case "block-break" -> 1.0D;
            case "block-place" -> 1.0D;
            case "mob-kill" -> 5.0D;
            case "fish-catch" -> 8.0D;
            case "craft" -> 2.0D;
            case "smelt" -> 1.0D;
            default -> 0.0D;
        };
    }

    private static double defaultXpPerMinute(String key) {
        return "playtime".equals(key) ? 2.0D : 0.0D;
    }

    static LevelingSettings parseLeveling(Map<String, Object> section, LevelingSettings fallback,
                                          ValidationResult validation, String path) {
        if (section.isEmpty()) {
            return fallback;
        }
        String formula = MapAccess.string(section, "formula", fallback.formula()).trim().toLowerCase(Locale.ROOT);
        long baseXp = MapAccess.longValue(section, "base-xp", fallback.baseXp());
        double growth = MapAccess.doubleValue(section, "growth", fallback.growth());
        long linearIncrement = MapAccess.longValue(section, "linear-increment", fallback.linearIncrement());
        int maxLevel = (int) MapAccess.longValue(section, "max-level", fallback.maxLevel());
        LevelingSettings settings = new LevelingSettings(formula, baseXp, growth, linearIncrement, maxLevel);
        settings.validate(validation, path);
        return settings;
    }
}
