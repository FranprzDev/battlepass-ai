package dev.franprz.battlepass.model;

import java.util.List;

/** One mission inside a season. */
public final class Mission {

    private final String id;
    private final String name;
    private final String description;
    private final MissionType type;
    private final ResetPeriod reset;
    private final long amount;
    private final long xp;
    private final List<String> targets;
    private final String icon;

    public Mission(String id, String name, String description, MissionType type, ResetPeriod reset,
                   long amount, long xp, List<String> targets, String icon) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.type = type;
        this.reset = reset;
        this.amount = amount;
        this.xp = xp;
        this.targets = List.copyOf(targets);
        this.icon = icon;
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

    public MissionType type() {
        return type;
    }

    public ResetPeriod reset() {
        return reset;
    }

    public long amount() {
        return amount;
    }

    public long xp() {
        return xp;
    }

    public List<String> targets() {
        return targets;
    }

    public String icon() {
        return icon;
    }

    public boolean matchesTarget(String candidate) {
        if (targets.isEmpty()) {
            return true;
        }
        if (candidate == null) {
            return false;
        }
        for (String target : targets) {
            if (target.equalsIgnoreCase(candidate)) {
                return true;
            }
        }
        return false;
    }
}
