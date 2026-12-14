package dev.franprz.battlepass.model;

import java.util.Locale;

/** Reward track. Premium needs the premium flag or the configured permission. */
public enum Track {
    FREE,
    PREMIUM;

    public static Track parse(String raw) {
        if (raw == null) {
            return FREE;
        }
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return FREE;
        }
    }
}
