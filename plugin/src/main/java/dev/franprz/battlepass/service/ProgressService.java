package dev.franprz.battlepass.service;

import dev.franprz.battlepass.BattlePassPlugin;
import dev.franprz.battlepass.config.ActionXp;
import dev.franprz.battlepass.leveling.LevelCurve;
import dev.franprz.battlepass.model.Mission;
import dev.franprz.battlepass.model.MissionType;
import dev.franprz.battlepass.model.PlayerProgress;
import dev.franprz.battlepass.model.ResetPeriod;
import dev.franprz.battlepass.model.Reward;
import dev.franprz.battlepass.model.Season;
import dev.franprz.battlepass.model.Track;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.WeekFields;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * The one place that reads and changes player progress: XP, levels, mission progress, claims and
 * the daily/weekly reset boundaries.
 */
public final class ProgressService {

    /** Outcome of a claim attempt, mapped to a message by the command and the GUI. */
    public enum ClaimResult {
        OK,
        LOCKED,
        PREMIUM_LOCKED,
        ALREADY_CLAIMED,
        NO_REWARDS,
        INVALID_LEVEL,
        UNAVAILABLE
    }

    private final BattlePassPlugin plugin;
    private final Map<UUID, Map<String, PlayerProgress>> cache = new ConcurrentHashMap<>();
    private final Map<String, Long> cooldowns = new ConcurrentHashMap<>();

    public ProgressService(BattlePassPlugin plugin) {
        this.plugin = plugin;
    }

    public LevelCurve curve() {
        Season season = plugin.seasons().active();
        return season == null ? plugin.settings().leveling().toCurve() : season.leveling().toCurve();
    }

    public PlayerProgress progress(Player player) {
        Season season = plugin.seasons().active();
        if (season == null) {
            return null;
        }
        return progress(player.getUniqueId(), season.id());
    }

    public PlayerProgress progress(UUID uuid, String seasonId) {
        Map<String, PlayerProgress> bySeason = cache.computeIfAbsent(uuid, this::loadSeasons);
        return bySeason.computeIfAbsent(seasonId, key -> new PlayerProgress(uuid, key));
    }

    private Map<String, PlayerProgress> loadSeasons(UUID uuid) {
        Map<String, PlayerProgress> loaded = new ConcurrentHashMap<>();
        try {
            loaded.putAll(plugin.storage().load(uuid));
        } catch (Throwable ex) {
            plugin.getLogger().log(Level.SEVERE, "Could not load progress for " + uuid, ex);
        }
        return loaded;
    }

    /** Drops a player from memory, saving anything still dirty. */
    public void unload(UUID uuid) {
        Map<String, PlayerProgress> removed = cache.remove(uuid);
        if (removed == null) {
            return;
        }
        for (PlayerProgress progress : removed.values()) {
            if (progress.dirty()) {
                plugin.saveAsync(progress);
            }
        }
    }

    public void saveAll() {
        List<PlayerProgress> dirty = new ArrayList<>();
        for (Map<String, PlayerProgress> bySeason : cache.values()) {
            for (PlayerProgress progress : bySeason.values()) {
                if (progress.dirty()) {
                    dirty.add(progress);
                }
            }
        }
        if (!dirty.isEmpty()) {
            plugin.storage().saveAll(dirty);
        }
    }

    // ---------------------------------------------------------------- XP

    public double multiplier(Player player) {
        double multiplier = plugin.settings().globalMultiplier();
        double best = 1.0D;
        for (Map.Entry<String, Double> entry : plugin.settings().permissionMultipliers().entrySet()) {
            if (player.hasPermission(entry.getKey())) {
                best = Math.max(best, entry.getValue());
            }
        }
        return multiplier * best;
    }

    public void addXp(Player player, double amount) {
        PlayerProgress progress = progress(player);
        if (progress == null || amount <= 0) {
            return;
        }
        ensureResets(progress);
        LevelCurve curve = curve();
        int before = curve.levelForXp(progress.xp());
        progress.addXp(Math.max(1L, Math.round(amount)));
        int after = curve.levelForXp(progress.xp());
        if (after > before) {
            plugin.messages().sendPrefixed(player, "level-up", "level", String.valueOf(after));
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8F, 1.2F);
        }
        plugin.gui().refresh(player);
    }

    /** Adds XP without the multiplier, used for mission rewards and admin commands. */
    public void addRawXp(Player player, long amount) {
        PlayerProgress progress = progress(player);
        if (progress == null || amount <= 0) {
            return;
        }
        ensureResets(progress);
        LevelCurve curve = curve();
        int before = curve.levelForXp(progress.xp());
        progress.addXp(amount);
        int after = curve.levelForXp(progress.xp());
        if (after > before) {
            plugin.messages().sendPrefixed(player, "level-up", "level", String.valueOf(after));
        }
        plugin.gui().refresh(player);
    }

    public void setLevel(Player player, int level) {
        PlayerProgress progress = progress(player);
        if (progress == null) {
            return;
        }
        LevelCurve curve = curve();
        int target = Math.max(1, Math.min(level, curve.maxLevel()));
        progress.setXp(curve.totalXpForLevel(target));
        plugin.saveAsync(progress);
        plugin.gui().refresh(player);
    }

    // ------------------------------------------------------------ actions

    public void handleAction(Player player, MissionType type, String target, int count) {
        PlayerProgress progress = progress(player);
        Season season = plugin.seasons().active();
        if (progress == null || season == null || count <= 0) {
            return;
        }
        ensureResets(progress);

        String actionKey = actionKey(type);
        if (actionKey != null) {
            ActionXp action = plugin.settings().action(actionKey);
            if (action != null && action.enabled() && action.matchesTarget(target) && cooldownReady(player, action)) {
                addXp(player, action.xp() * count * multiplier(player));
            }
        }

        for (Mission mission : season.missions().values()) {
            if (mission.type() != type || !mission.matchesTarget(target)) {
                continue;
            }
            PlayerProgress.MissionState state = progress.mission(mission.id());
            if (state.completed()) {
                continue;
            }
            state.add(count, mission.amount());
            progress.touch();
            if (state.completed()) {
                completeMission(player, mission);
            }
        }
    }

    private void completeMission(Player player, Mission mission) {
        plugin.messages().sendPrefixed(player, "mission-complete",
                "mission", mission.name(), "xp", String.valueOf(mission.xp()));
        if (mission.xp() > 0) {
            addRawXp(player, mission.xp());
        }
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7F, 1.4F);
        plugin.saveAsync(progress(player));
    }

    private boolean cooldownReady(Player player, ActionXp action) {
        if (action.cooldownSeconds() <= 0) {
            return true;
        }
        String key = player.getUniqueId() + "|" + action.key();
        long now = System.currentTimeMillis();
        Long last = cooldowns.get(key);
        if (last != null && now - last < action.cooldownSeconds() * 1000L) {
            return false;
        }
        cooldowns.put(key, now);
        return true;
    }

    private static String actionKey(MissionType type) {
        return switch (type) {
            case BLOCK_BREAK -> "block-break";
            case BLOCK_PLACE -> "block-place";
            case MOB_KILL -> "mob-kill";
            case FISH_CATCH -> "fish-catch";
            case CRAFT -> "craft";
            case SMELT -> "smelt";
            default -> null;
        };
    }

    // ------------------------------------------------------------- resets

    public void ensureResets(PlayerProgress progress) {
        Season season = plugin.seasons().active();
        if (season == null) {
            return;
        }
        LocalDate today = LocalDate.now(ZoneId.systemDefault());
        String dailyKey = today.toString();
        if (!dailyKey.equals(progress.dailyResetKey())) {
            resetMissions(progress, season, ResetPeriod.DAILY);
            progress.setDailyResetKey(dailyKey);
        }
        String weeklyKey = weekKey(today);
        if (!weeklyKey.equals(progress.weeklyResetKey())) {
            resetMissions(progress, season, ResetPeriod.WEEKLY);
            progress.setWeeklyResetKey(weeklyKey);
        }
    }

    private void resetMissions(PlayerProgress progress, Season season, ResetPeriod period) {
        for (Mission mission : season.missions().values()) {
            if (mission.reset() == period) {
                progress.mission(mission.id()).reset();
            }
        }
        progress.touch();
    }

    private static String weekKey(LocalDate date) {
        WeekFields fields = WeekFields.ISO;
        int week = date.get(fields.weekOfWeekBasedYear());
        int year = date.get(fields.weekBasedYear());
        return String.format(Locale.ROOT, "%d-W%02d", year, week);
    }

    // ------------------------------------------------------------ playtime

    /** Called once a minute: playtime XP and PLAY_TIME missions. */
    public void tickPlaytime() {
        Season season = plugin.seasons().active();
        if (season == null) {
            return;
        }
        ActionXp playtime = plugin.settings().action("playtime");
        boolean enabled = playtime != null && playtime.enabled();
        for (Player player : Bukkit.getOnlinePlayers()) {
            PlayerProgress progress = progress(player);
            if (progress == null) {
                continue;
            }
            ensureResets(progress);
            progress.addPlaytimeMinutes(1L);
            if (enabled && playtime.xpPerMinute() > 0) {
                addXp(player, playtime.xpPerMinute() * multiplier(player));
            }
            for (Mission mission : season.missions().values()) {
                if (mission.type() != MissionType.PLAY_TIME) {
                    continue;
                }
                PlayerProgress.MissionState state = progress.mission(mission.id());
                if (state.completed()) {
                    continue;
                }
                state.add(1L, mission.amount());
                progress.touch();
                if (state.completed()) {
                    completeMission(player, mission);
                }
            }
        }
    }

    // -------------------------------------------------------------- claims

    public boolean hasPremium(Player player, PlayerProgress progress) {
        if (plugin.settings().premiumRequirePermission()) {
            return player.hasPermission(plugin.settings().premiumPermission());
        }
        return progress.premium() || player.hasPermission(plugin.settings().premiumPermission());
    }

    public ClaimResult claim(Player player, int level, Track track) {
        PlayerProgress progress = progress(player);
        Season season = plugin.seasons().active();
        if (progress == null || season == null) {
            return ClaimResult.UNAVAILABLE;
        }
        LevelCurve curve = season.leveling().toCurve();
        if (level < 1 || level > curve.maxLevel()) {
            return ClaimResult.INVALID_LEVEL;
        }
        if (curve.levelForXp(progress.xp()) < level) {
            return ClaimResult.LOCKED;
        }
        if (track == Track.PREMIUM && !hasPremium(player, progress)) {
            return ClaimResult.PREMIUM_LOCKED;
        }
        if (progress.claimed(track).contains(level)) {
            return ClaimResult.ALREADY_CLAIMED;
        }
        List<Reward> rewards = season.rewards(track, level);
        if (rewards.isEmpty()) {
            return ClaimResult.NO_REWARDS;
        }
        for (Reward reward : rewards) {
            if (!plugin.rewards().canGrant(reward)) {
                return ClaimResult.UNAVAILABLE;
            }
        }
        for (Reward reward : rewards) {
            plugin.rewards().grant(player, reward);
        }
        progress.claimed(track).add(level);
        progress.touch();
        plugin.saveAsync(progress);
        plugin.messages().sendPrefixed(player, "reward-claimed",
                "level", String.valueOf(level), "track", track.name().toLowerCase(Locale.ROOT));
        if (plugin.settings().broadcastClaims()) {
            Bukkit.broadcast(plugin.messages().component("reward-broadcast",
                    "player", player.getName(), "level", String.valueOf(level),
                    "track", track.name().toLowerCase(Locale.ROOT)));
        }
        plugin.gui().refresh(player);
        return ClaimResult.OK;
    }

    // --------------------------------------------------------------- admin

    public void reset(UUID uuid, String seasonId) {
        Map<String, PlayerProgress> bySeason = cache.get(uuid);
        if (bySeason != null) {
            bySeason.remove(seasonId);
        }
        plugin.storage().delete(uuid, seasonId);
    }

    public void setPremium(UUID uuid, String seasonId, boolean premium) {
        PlayerProgress progress = progress(uuid, seasonId);
        progress.setPremium(premium);
        plugin.saveAsync(progress);
    }

    /** Number of missions this player has completed in the active season. */
    public int completedMissions(PlayerProgress progress, Season season) {
        int count = 0;
        for (Mission mission : season.missions().values()) {
            PlayerProgress.MissionState state = progress.missions().get(mission.id());
            if (state != null && state.completed()) {
                count++;
            }
        }
        return count;
    }
}
