package dev.franprz.battlepass.config;

import java.util.LinkedHashMap;
import java.util.Map;

/** Parsed {@code config.yml}: storage, season selection, leveling, XP sources and messages. */
public final class PluginSettings {

    public enum StorageType {
        YAML,
        SQLITE
    }

    private final StorageType storageType;
    private final String sqliteFile;
    private final int saveIntervalSeconds;
    private final String activeSeason;
    private final String seasonDirectory;
    private final boolean autoCreateSeason;
    private final LevelingSettings leveling;
    private final Map<String, ActionXp> actions;
    private final double globalMultiplier;
    private final Map<String, Double> permissionMultipliers;
    private final boolean premiumRequirePermission;
    private final String premiumPermission;
    private final String guiTitle;
    private final int guiRows;
    private final String fillMaterial;
    private final boolean broadcastClaims;
    private final Map<String, String> messages;

    public PluginSettings(StorageType storageType, String sqliteFile, int saveIntervalSeconds,
                          String activeSeason, String seasonDirectory, boolean autoCreateSeason,
                          LevelingSettings leveling, Map<String, ActionXp> actions, double globalMultiplier,
                          Map<String, Double> permissionMultipliers, boolean premiumRequirePermission,
                          String premiumPermission, String guiTitle, int guiRows, String fillMaterial,
                          boolean broadcastClaims, Map<String, String> messages) {
        this.storageType = storageType;
        this.sqliteFile = sqliteFile;
        this.saveIntervalSeconds = saveIntervalSeconds;
        this.activeSeason = activeSeason;
        this.seasonDirectory = seasonDirectory;
        this.autoCreateSeason = autoCreateSeason;
        this.leveling = leveling;
        this.actions = new LinkedHashMap<>(actions);
        this.globalMultiplier = globalMultiplier;
        this.permissionMultipliers = new LinkedHashMap<>(permissionMultipliers);
        this.premiumRequirePermission = premiumRequirePermission;
        this.premiumPermission = premiumPermission;
        this.guiTitle = guiTitle;
        this.guiRows = guiRows;
        this.fillMaterial = fillMaterial;
        this.broadcastClaims = broadcastClaims;
        this.messages = new LinkedHashMap<>(messages);
    }

    public StorageType storageType() {
        return storageType;
    }

    public String sqliteFile() {
        return sqliteFile;
    }

    public int saveIntervalSeconds() {
        return saveIntervalSeconds;
    }

    public String activeSeason() {
        return activeSeason;
    }

    public String seasonDirectory() {
        return seasonDirectory;
    }

    public boolean autoCreateSeason() {
        return autoCreateSeason;
    }

    public LevelingSettings leveling() {
        return leveling;
    }

    public Map<String, ActionXp> actions() {
        return actions;
    }

    public ActionXp action(String key) {
        return actions.get(key);
    }

    public double globalMultiplier() {
        return globalMultiplier;
    }

    public Map<String, Double> permissionMultipliers() {
        return permissionMultipliers;
    }

    public boolean premiumRequirePermission() {
        return premiumRequirePermission;
    }

    public String premiumPermission() {
        return premiumPermission;
    }

    public String guiTitle() {
        return guiTitle;
    }

    public int guiRows() {
        return guiRows;
    }

    public String fillMaterial() {
        return fillMaterial;
    }

    public boolean broadcastClaims() {
        return broadcastClaims;
    }

    public Map<String, String> messages() {
        return messages;
    }
}
