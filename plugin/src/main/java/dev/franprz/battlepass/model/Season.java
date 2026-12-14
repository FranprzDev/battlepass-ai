package dev.franprz.battlepass.model;

import dev.franprz.battlepass.config.LevelingSettings;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A season: missions, reward tracks and (optionally) its own level curve. */
public final class Season {

    private final String id;
    private final String name;
    private final String description;
    private final Instant startsAt;
    private final Instant endsAt;
    private final LevelingSettings leveling;
    private final Map<String, Mission> missions;
    private final Map<Integer, List<Reward>> freeRewards;
    private final Map<Integer, List<Reward>> premiumRewards;

    public Season(String id, String name, String description, Instant startsAt, Instant endsAt,
                  LevelingSettings leveling, Map<String, Mission> missions,
                  Map<Integer, List<Reward>> freeRewards, Map<Integer, List<Reward>> premiumRewards) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.leveling = leveling;
        this.missions = new LinkedHashMap<>(missions);
        this.freeRewards = new LinkedHashMap<>(freeRewards);
        this.premiumRewards = new LinkedHashMap<>(premiumRewards);
    }

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }

    public String description() {
        return description;
    }

    public Instant startsAt() {
        return startsAt;
    }

    public Instant endsAt() {
        return endsAt;
    }

    public LevelingSettings leveling() {
        return leveling;
    }

    public Map<String, Mission> missions() {
        return missions;
    }

    public Mission mission(String id) {
        return missions.get(id);
    }

    public Map<Integer, List<Reward>> rewards(Track track) {
        return track == Track.PREMIUM ? premiumRewards : freeRewards;
    }

    public List<Reward> rewards(Track track, int level) {
        return rewards(track).getOrDefault(level, List.of());
    }

    public int rewardCount() {
        int total = 0;
        for (List<Reward> list : freeRewards.values()) {
            total += list.size();
        }
        for (List<Reward> list : premiumRewards.values()) {
            total += list.size();
        }
        return total;
    }

    public boolean isRunning(Instant now) {
        if (startsAt != null && now.isBefore(startsAt)) {
            return false;
        }
        return endsAt == null || !now.isAfter(endsAt);
    }
}
