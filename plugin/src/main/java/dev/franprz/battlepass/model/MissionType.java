package dev.franprz.battlepass.model;

import java.util.Locale;

/** What a mission counts. Each constant maps to one server event. */
public enum MissionType {
    BLOCK_BREAK(true),
    BLOCK_PLACE(true),
    MOB_KILL(true),
    FISH_CATCH(false),
    CRAFT(true),
    SMELT(true),
    PLAY_TIME(false),
    ENCHANT(false),
    TAME(true),
    BREED(true);

    private final boolean targetable;

    MissionType(boolean targetable) {
        this.targetable = targetable;
    }

    /** Whether {@code targets} may narrow this type to specific materials or entity types. */
    public boolean targetable() {
        return targetable;
    }

    public static MissionType parse(String raw) {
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
