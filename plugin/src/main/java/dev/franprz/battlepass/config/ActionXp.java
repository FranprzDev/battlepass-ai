package dev.franprz.battlepass.config;

import java.util.List;

/**
 * XP settings for one tracked action, such as breaking blocks or catching fish.
 *
 * <p>{@code targets} narrows the action to specific materials or entity types. An empty list
 * means every block, mob, item or fish counts.</p>
 */
public final class ActionXp {

    private final String key;
    private final boolean enabled;
    private final double xp;
    private final double xpPerMinute;
    private final int cooldownSeconds;
    private final List<String> targets;
    private final boolean hostileOnly;

    public ActionXp(String key, boolean enabled, double xp, double xpPerMinute,
                    int cooldownSeconds, List<String> targets, boolean hostileOnly) {
        this.key = key;
        this.enabled = enabled;
        this.xp = xp;
        this.xpPerMinute = xpPerMinute;
        this.cooldownSeconds = cooldownSeconds;
        this.targets = List.copyOf(targets);
        this.hostileOnly = hostileOnly;
    }

    public String key() {
        return key;
    }

    public boolean enabled() {
        return enabled;
    }

    public double xp() {
        return xp;
    }

    public double xpPerMinute() {
        return xpPerMinute;
    }

    public int cooldownSeconds() {
        return cooldownSeconds;
    }

    public List<String> targets() {
        return targets;
    }

    public boolean hostileOnly() {
        return hostileOnly;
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
