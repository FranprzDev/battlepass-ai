package dev.franprz.battlepass.model;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** One player's progress inside one season. */
public final class PlayerProgress {

    /** Progress for a single mission. */
    public static final class MissionState {
        private long progress;
        private boolean completed;

        public MissionState(long progress, boolean completed) {
            this.progress = progress;
            this.completed = completed;
        }

        public long progress() {
            return progress;
        }

        public boolean completed() {
            return completed;
        }

        public void add(long amount, long cap) {
            if (completed) {
                return;
            }
            progress = Math.min(cap, progress + Math.max(0L, amount));
            if (progress >= cap) {
                completed = true;
            }
        }

        /** Restores a state read from storage. */
        public void restore(long progress, boolean completed) {
            this.progress = Math.max(0L, progress);
            this.completed = completed;
        }

        public void reset() {
            progress = 0L;
            completed = false;
        }
    }

    private final UUID uuid;
    private final String seasonId;
    private long xp;
    private boolean premium;
    private final Set<Integer> claimedFree = new LinkedHashSet<>();
    private final Set<Integer> claimedPremium = new LinkedHashSet<>();
    private final Map<String, MissionState> missions = new LinkedHashMap<>();
    private String dailyResetKey = "";
    private String weeklyResetKey = "";
    private long playtimeMinutes;
    private boolean dirty;

    public PlayerProgress(UUID uuid, String seasonId) {
        this.uuid = uuid;
        this.seasonId = seasonId;
    }

    public UUID uuid() {
        return uuid;
    }

    public String seasonId() {
        return seasonId;
    }

    public long xp() {
        return xp;
    }

    public void setXp(long xp) {
        this.xp = Math.max(0L, xp);
        this.dirty = true;
    }

    public void addXp(long amount) {
        setXp(this.xp + amount);
    }

    public boolean premium() {
        return premium;
    }

    public void setPremium(boolean premium) {
        this.premium = premium;
        this.dirty = true;
    }

    public Set<Integer> claimedFree() {
        return claimedFree;
    }

    public Set<Integer> claimedPremium() {
        return claimedPremium;
    }

    public Set<Integer> claimed(Track track) {
        return track == Track.PREMIUM ? claimedPremium : claimedFree;
    }

    public Map<String, MissionState> missions() {
        return missions;
    }

    public MissionState mission(String id) {
        return missions.computeIfAbsent(id, key -> new MissionState(0L, false));
    }

    public String dailyResetKey() {
        return dailyResetKey;
    }

    public void setDailyResetKey(String key) {
        this.dailyResetKey = key == null ? "" : key;
        this.dirty = true;
    }

    public String weeklyResetKey() {
        return weeklyResetKey;
    }

    public void setWeeklyResetKey(String key) {
        this.weeklyResetKey = key == null ? "" : key;
        this.dirty = true;
    }

    public long playtimeMinutes() {
        return playtimeMinutes;
    }

    public void addPlaytimeMinutes(long minutes) {
        this.playtimeMinutes += Math.max(0L, minutes);
        this.dirty = true;
    }

    public boolean dirty() {
        return dirty;
    }

    public void markClean() {
        this.dirty = false;
    }

    public void touch() {
        this.dirty = true;
    }
}
