package dev.franprz.battlepass;

import dev.franprz.battlepass.util.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;

import java.util.LinkedHashMap;
import java.util.Map;

/** Message catalogue loaded from {@code config.yml}, with English defaults. */
public final class Messages {

    private static final Map<String, String> DEFAULTS = defaults();

    private final Map<String, String> messages;
    private final String prefix;

    public Messages(Map<String, String> configured) {
        Map<String, String> merged = new LinkedHashMap<>(DEFAULTS);
        merged.putAll(configured);
        this.messages = merged;
        this.prefix = merged.getOrDefault("prefix", "&8[&6BattlePass&8] &r");
    }

    private static Map<String, String> defaults() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("prefix", "&8[&6BattlePass&8] &r");
        map.put("no-permission", "&cYou do not have permission to do that.");
        map.put("player-only", "&cThat command only works for a player in game.");
        map.put("unknown-player", "&cPlayer not found: {player}");
        map.put("level-up", "&6&lLEVEL UP &r&7You reached level &e{level}&7.");
        map.put("mission-complete", "&aMission complete &8- &f{mission} &8(&e+{xp} XP&8)");
        map.put("reward-claimed", "&aClaimed level &e{level} &arewards ({track}).");
        map.put("reward-broadcast", "&e{player} &7claimed level &e{level} &7of the &6{track} &7track.");
        map.put("already-claimed", "&cYou already claimed that level.");
        map.put("level-locked", "&cYou need level &e{level} &cfirst.");
        map.put("premium-locked", "&cThe premium track is locked for you.");
        map.put("no-rewards", "&cThat level has no rewards configured.");
        map.put("reward-unavailable", "&cThis reward needs an economy or permission plugin that is not installed. Ask an admin.");
        map.put("reload-ok", "&aReloaded &7({missions} missions, {rewards} rewards, season {season}).");
        map.put("reload-failed", "&cReload failed, keeping the previous config: &7{errors}");
        map.put("season-created", "&aSeason &e{id} &acreated.");
        map.put("season-activated", "&aSeason &e{id} &ais now active.");
        map.put("season-unknown", "&cNo season called {id}.");
        map.put("season-list", "&7Seasons: &f{seasons}");
        map.put("xp-given", "&aGave &e{amount} XP &ato &f{player}&a.");
        map.put("level-set", "&aSet &f{player} &ato level &e{level}&a.");
        map.put("progress-reset", "&aReset progress for &f{player}&a.");
        map.put("premium-granted", "&aPremium unlocked for &f{player}&a.");
        map.put("premium-removed", "&aPremium removed from &f{player}&a.");
        map.put("invalid-amount", "&cThat is not a valid amount.");
        map.put("no-season", "&cNo active season is loaded. Check the console.");
        map.put("validate-ok", "&aConfig looks valid. &7{season}: {missions} missions, {rewards} rewards.");
        map.put("validate-issues", "&cValidation found problems: &7{issues}");
        map.put("usage", "&7Usage: &f{usage}");
        map.put("help", String.join("\n",
                "&8&m                                        ",
                "&6BattlePass &7- commands",
                "&e/bp &7open the menu",
                "&e/bp missions &7list missions",
                "&e/bp rewards [free|premium] &7open a reward track",
                "&e/bp claim <level> [premium] &7claim one level",
                "&e/bp admin reload &7reload config and seasons",
                "&e/bp admin validate &7check the config without loading it",
                "&e/bp admin season create <id> [name] &7new season file",
                "&e/bp admin season activate <id> &7switch season",
                "&e/bp admin xp give <player> <amount> &7grant XP",
                "&e/bp admin level set <player> <level> &7set a level",
                "&e/bp admin premium give|take <player> &7premium track",
                "&e/bp admin reset <player> &7wipe this season's progress",
                "&8&m                                        "));
        return map;
    }

    public String raw(String key) {
        return messages.getOrDefault(key, key);
    }

    public Component component(String key, String... pairs) {
        return Text.c(prefix + Text.fill(raw(key), pairs));
    }

    public void send(CommandSender sender, String key, String... pairs) {
        String body = raw(key);
        for (String line : body.split("\n")) {
            sender.sendMessage(Text.c(Text.fill(line, pairs)));
        }
    }

    /** Same as {@link #send} but with the prefix in front, for one-line feedback. */
    public void sendPrefixed(CommandSender sender, String key, String... pairs) {
        sender.sendMessage(component(key, pairs));
    }
}
