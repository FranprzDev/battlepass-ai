package dev.franprz.battlepass.model;

import java.util.Locale;

/** When a mission's progress starts over. */
public enum ResetPeriod {
    DAILY,
    WEEKLY,
    SEASONAL;

    public static ResetPeriod parse(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
