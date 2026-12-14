package dev.franprz.battlepass;

import dev.franprz.battlepass.command.BattlePassCommand;
import dev.franprz.battlepass.config.ParseResult;
import dev.franprz.battlepass.config.PluginSettings;
import dev.franprz.battlepass.config.SeasonParser;
import dev.franprz.battlepass.config.SettingsParser;
import dev.franprz.battlepass.config.ValidationResult;
import dev.franprz.battlepass.gui.GuiManager;
import dev.franprz.battlepass.gui.MenuListener;
import dev.franprz.battlepass.listener.ActionListener;
import dev.franprz.battlepass.listener.PlayerListener;
import dev.franprz.battlepass.listener.PlaytimeTask;
import dev.franprz.battlepass.model.PlayerProgress;
import dev.franprz.battlepass.model.Season;
import dev.franprz.battlepass.service.ProgressService;
import dev.franprz.battlepass.service.RewardService;
import dev.franprz.battlepass.service.SeasonManager;
import dev.franprz.battlepass.service.VaultHook;
import dev.franprz.battlepass.storage.SqliteStorage;
import dev.franprz.battlepass.storage.Storage;
import dev.franprz.battlepass.storage.YamlStorage;
import dev.franprz.battlepass.util.YamlMaps;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * BattlePass: seasons, missions, XP and free/premium reward tracks.
 *
 * <p>Everything the plugin runs on lives in YAML under {@code plugins/BattlePass/}. The companion
 * MCP server in {@code mcp/} edits those same files, and {@code /bp admin reload} applies them
 * without a restart.</p>
 */
public final class BattlePassPlugin extends JavaPlugin {

    private PluginSettings settings;
    private Messages messages;
    private Storage storage;
    private SeasonManager seasons;
    private ProgressService progress;
    private RewardService rewards;
    private GuiManager gui;
    private VaultHook vault;
    private final Map<String, PermissionAttachment> sessionPermissions = new ConcurrentHashMap<>();
    private BukkitTask saveTask;
    private BukkitTask playtimeTask;
    private String lastReloadIssues = "unknown error";

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (!loadSettings()) {
            getLogger().severe("config.yml has errors; disabling BattlePass.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        if (!initStorage()) {
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        seasons = new SeasonManager(this);
        if (!seasons.reload(settings)) {
            getLogger().severe("No usable season could be loaded; disabling BattlePass.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        progress = new ProgressService(this);
        rewards = new RewardService(this);
        gui = new GuiManager(this);
        vault = new VaultHook();
        vault.init();

        getServer().getPluginManager().registerEvents(new MenuListener(gui), this);
        getServer().getPluginManager().registerEvents(new ActionListener(this), this);
        getServer().getPluginManager().registerEvents(new PlayerListener(this), this);

        PluginCommand command = getCommand("battlepass");
        if (command != null) {
            BattlePassCommand executor = new BattlePassCommand(this);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }

        scheduleTasks();

        Season season = seasons.active();
        getLogger().info("BattlePass enabled: season '" + season.id() + "', "
                + season.missions().size() + " missions, " + season.rewardCount() + " rewards, storage "
                + storage.describe() + (vault.available() ? ", Vault economy found" : ""));
    }

    @Override
    public void onDisable() {
        if (saveTask != null) {
            saveTask.cancel();
        }
        if (playtimeTask != null) {
            playtimeTask.cancel();
        }
        if (progress != null) {
            progress.saveAll();
        }
        if (storage != null) {
            storage.close();
        }
        sessionPermissions.clear();
        getLogger().info("BattlePass disabled.");
    }

    // ------------------------------------------------------------- loading

    private boolean loadSettings() {
        File file = new File(getDataFolder(), "config.yml");
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ParseResult<PluginSettings> result = SettingsParser.parse(YamlMaps.toMap(yaml));
        if (result.validation().hasErrors()) {
            for (var issue : result.validation().errors()) {
                getLogger().severe("config.yml " + issue);
            }
            lastReloadIssues = result.validation().describe();
            return false;
        }
        for (var warning : result.validation().warnings()) {
            getLogger().warning("config.yml " + warning);
        }
        this.settings = result.value();
        this.messages = new Messages(settings.messages());
        return true;
    }

    private boolean initStorage() {
        if (storage != null) {
            storage.close();
        }
        if (settings.storageType() == PluginSettings.StorageType.SQLITE) {
            try {
                SqliteStorage sqlite = new SqliteStorage(new File(getDataFolder(), settings.sqliteFile()), getLogger());
                sqlite.init();
                this.storage = sqlite;
                return true;
            } catch (Throwable ex) {
                getLogger().log(Level.SEVERE, "SQLite storage failed, falling back to YAML", ex);
            }
        }
        try {
            YamlStorage yaml = new YamlStorage(getDataFolder(), getLogger());
            yaml.init();
            this.storage = yaml;
            return true;
        } catch (Throwable ex) {
            getLogger().log(Level.SEVERE, "YAML storage failed", ex);
            return false;
        }
    }

    /** Re-reads config.yml and every season file. Keeps the running config when the new one is invalid. */
    public boolean reloadAll() {
        PluginSettings previousSettings = settings;
        Messages previousMessages = messages;
        if (!loadSettings()) {
            settings = previousSettings;
            messages = previousMessages;
            return false;
        }
        if (!seasons.reload(settings)) {
            settings = previousSettings;
            messages = previousMessages;
            lastReloadIssues = seasons.validation().describe();
            return false;
        }
        scheduleTasks();
        return true;
    }

    /** Parses config.yml and every season file without applying anything. */
    public ValidationResult validateFiles() {
        ValidationResult result = new ValidationResult();
        File configFile = new File(getDataFolder(), "config.yml");
        ParseResult<PluginSettings> config = SettingsParser.parse(
                YamlMaps.toMap(YamlConfiguration.loadConfiguration(configFile)));
        result.addAll(config.validation());

        File directory = new File(getDataFolder(), settings == null ? "seasons" : settings.seasonDirectory());
        File[] files = directory.listFiles((dir, name) -> name.endsWith(".yml"));
        if (files != null) {
            for (File file : files) {
                ParseResult<Season> season = SeasonParser.parse(
                        YamlMaps.toMap(YamlConfiguration.loadConfiguration(file)),
                        settings == null ? null : settings.leveling());
                result.addAll(season.validation());
            }
        }
        return result;
    }

    private void scheduleTasks() {
        if (saveTask != null) {
            saveTask.cancel();
        }
        if (playtimeTask != null) {
            playtimeTask.cancel();
        }
        playtimeTask = getServer().getScheduler().runTaskTimer(this, new PlaytimeTask(this), 1200L, 1200L);
        long interval = Math.max(30L, settings.saveIntervalSeconds()) * 20L;
        saveTask = getServer().getScheduler().runTaskTimerAsynchronously(this, () -> {
            try {
                progress.saveAll();
            } catch (Throwable ex) {
                getLogger().log(Level.WARNING, "Periodic save failed", ex);
            }
        }, interval, interval);
    }

    /** Persists one player's progress off the main thread. */
    public void saveAsync(PlayerProgress progress) {
        if (progress == null) {
            return;
        }
        if (!isEnabled()) {
            storage.save(progress);
            progress.markClean();
            return;
        }
        getServer().getScheduler().runTaskAsynchronously(this, () -> {
            storage.save(progress);
            progress.markClean();
        });
    }

    /** Writes the active season id back to config.yml so restarts keep the choice. */
    public void updateActiveSeasonInConfig(String id) {
        File file = new File(getDataFolder(), "config.yml");
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        yaml.set("season.active", id);
        try {
            yaml.save(file);
        } catch (IOException ex) {
            getLogger().log(Level.WARNING, "Could not persist the active season", ex);
        }
        if (settings != null) {
            PluginSettings updated = new PluginSettings(settings.storageType(), settings.sqliteFile(),
                    settings.saveIntervalSeconds(), id, settings.seasonDirectory(), settings.autoCreateSeason(),
                    settings.leveling(), settings.actions(), settings.globalMultiplier(),
                    settings.permissionMultipliers(), settings.premiumRequirePermission(),
                    settings.premiumPermission(), settings.guiTitle(), settings.guiRows(),
                    settings.fillMaterial(), settings.broadcastClaims(), settings.messages());
            this.settings = updated;
        }
    }

    // -------------------------------------------------------------- getters

    public PluginSettings settings() {
        return settings;
    }

    public Messages messages() {
        return messages;
    }

    public Storage storage() {
        return storage;
    }

    public SeasonManager seasons() {
        return seasons;
    }

    public ProgressService progress() {
        return progress;
    }

    public RewardService rewards() {
        return rewards;
    }

    public GuiManager gui() {
        return gui;
    }

    public VaultHook vault() {
        return vault;
    }

    public Map<String, PermissionAttachment> sessionPermissions() {
        return sessionPermissions;
    }

    public String lastReloadIssues() {
        return lastReloadIssues;
    }
}
