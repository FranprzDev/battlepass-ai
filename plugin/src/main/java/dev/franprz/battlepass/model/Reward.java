package dev.franprz.battlepass.model;

import java.util.Locale;

/**
 * One reward on a track at a level.
 *
 * <p>{@code material} and {@code amount} serve {@link Type#ITEM}; {@code command} serves
 * {@link Type#COMMAND}; {@code permission} and {@code durationDays} serve {@link Type#PERMISSION};
 * {@code amount} serves {@link Type#MONEY}.</p>
 */
public final class Reward {

    public enum Type {
        ITEM,
        COMMAND,
        PERMISSION,
        MONEY
    }

    public enum Runner {
        CONSOLE,
        PLAYER
    }

    private final Type type;
    private final String material;
    private final int amount;
    private final String command;
    private final Runner runner;
    private final String permission;
    private final int durationDays;
    private final String displayName;

    public Reward(Type type, String material, int amount, String command, Runner runner,
                  String permission, int durationDays, String displayName) {
        this.type = type;
        this.material = material;
        this.amount = amount;
        this.command = command;
        this.runner = runner;
        this.permission = permission;
        this.durationDays = durationDays;
        this.displayName = displayName;
    }

    public static Reward item(String material, int amount, String displayName) {
        return new Reward(Type.ITEM, material, amount, null, Runner.CONSOLE, null, 0, displayName);
    }

    public static Reward command(String command, Runner runner) {
        return new Reward(Type.COMMAND, null, 0, command, runner, null, 0, null);
    }

    public static Reward permission(String permission, int durationDays) {
        return new Reward(Type.PERMISSION, null, 0, null, Runner.CONSOLE, permission, durationDays, null);
    }

    public static Reward money(int amount) {
        return new Reward(Type.MONEY, null, amount, null, Runner.CONSOLE, null, 0, null);
    }

    public Type type() {
        return type;
    }

    public String material() {
        return material;
    }

    public int amount() {
        return amount;
    }

    public String command() {
        return command;
    }

    public Runner runner() {
        return runner;
    }

    public String permission() {
        return permission;
    }

    public int durationDays() {
        return durationDays;
    }

    public String displayName() {
        return displayName;
    }

    public static Type parseType(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return Type.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    public static Runner parseRunner(String raw) {
        if (raw == null) {
            return Runner.CONSOLE;
        }
        try {
            return Runner.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return Runner.CONSOLE;
        }
    }

    /** Short human readable summary, used by the GUI and by MCP responses. */
    public String summary() {
        return switch (type) {
            case ITEM -> amount + "x " + material;
            case COMMAND -> "command: " + command;
            case PERMISSION -> "permission: " + permission + (durationDays > 0 ? " (" + durationDays + "d)" : "");
            case MONEY -> "money: " + amount;
        };
    }
}
