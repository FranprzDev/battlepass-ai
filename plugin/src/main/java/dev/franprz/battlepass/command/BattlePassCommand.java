package dev.franprz.battlepass.command;

import dev.franprz.battlepass.BattlePassPlugin;
import dev.franprz.battlepass.config.ValidationIssue;
import dev.franprz.battlepass.config.ValidationResult;
import dev.franprz.battlepass.leveling.LevelCurve;
import dev.franprz.battlepass.model.PlayerProgress;
import dev.franprz.battlepass.model.Season;
import dev.franprz.battlepass.model.Track;
import dev.franprz.battlepass.service.ProgressService;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;

/** {@code /battlepass} for players, {@code /battlepass admin ...} for staff. */
public final class BattlePassCommand implements CommandExecutor, TabCompleter {

    private final BattlePassPlugin plugin;

    public BattlePassCommand(BattlePassPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            if (sender instanceof Player player) {
                plugin.gui().openMain(player);
            } else {
                plugin.messages().send(sender, "help");
            }
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "help" -> plugin.messages().send(sender, "help");
            case "menu", "open", "gui" -> withPlayer(sender, player -> plugin.gui().openMain(player));
            case "missions" -> withPlayer(sender, player -> plugin.gui().openMissions(player));
            case "rewards" -> withPlayer(sender, player -> {
                Track track = args.length > 1 && args[1].equalsIgnoreCase("premium") ? Track.PREMIUM : Track.FREE;
                plugin.gui().openRewards(player, track, 0);
            });
            case "premium" -> withPlayer(sender, player -> {
                PlayerProgress progress = plugin.progress().progress(player);
                if (progress == null) {
                    plugin.messages().sendPrefixed(sender, "no-season");
                    return;
                }
                sender.sendMessage(dev.franprz.battlepass.util.Text.c(plugin.progress().hasPremium(player, progress)
                        ? "&aYou have the premium track."
                        : "&cYou do not have the premium track yet."));
            });
            case "claim" -> withPlayer(sender, player -> {
                if (args.length < 2) {
                    plugin.messages().sendPrefixed(sender, "usage", "usage", "/bp claim <level> [premium]");
                    return;
                }
                int level = parseInt(args[1], -1);
                if (level < 1) {
                    plugin.messages().sendPrefixed(sender, "invalid-amount");
                    return;
                }
                Track track = args.length > 2 && args[2].equalsIgnoreCase("premium")
                        ? Track.PREMIUM : Track.FREE;
                ProgressService.ClaimResult result = plugin.progress().claim(player, level, track);
                switch (result) {
                    case OK -> {
                    }
                    case LOCKED -> plugin.messages().sendPrefixed(sender, "level-locked", "level", String.valueOf(level));
                    case PREMIUM_LOCKED -> plugin.messages().sendPrefixed(sender, "premium-locked");
                    case ALREADY_CLAIMED -> plugin.messages().sendPrefixed(sender, "already-claimed");
                    case NO_REWARDS -> plugin.messages().sendPrefixed(sender, "no-rewards");
                    case UNAVAILABLE -> plugin.messages().sendPrefixed(sender, "reward-unavailable");
                    case INVALID_LEVEL -> plugin.messages().sendPrefixed(sender, "invalid-amount");
                }
            });
            case "admin", "adm" -> admin(sender, Arrays.copyOfRange(args, 1, args.length));
            default -> plugin.messages().send(sender, "help");
        }
        return true;
    }

    private void admin(CommandSender sender, String[] args) {
        if (!sender.hasPermission("battlepass.admin")) {
            plugin.messages().sendPrefixed(sender, "no-permission");
            return;
        }
        if (args.length == 0) {
            plugin.messages().send(sender, "help");
            return;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "reload" -> reload(sender);
            case "validate" -> validate(sender);
            case "season" -> season(sender, args);
            case "xp" -> xp(sender, args);
            case "level" -> level(sender, args);
            case "premium" -> premium(sender, args);
            case "reset" -> reset(sender, args);
            default -> plugin.messages().send(sender, "help");
        }
    }

    private void reload(CommandSender sender) {
        boolean ok = plugin.reloadAll();
        if (!ok) {
            plugin.messages().sendPrefixed(sender, "reload-failed", "errors", plugin.lastReloadIssues());
            return;
        }
        Season season = plugin.seasons().active();
        plugin.messages().sendPrefixed(sender, "reload-ok",
                "missions", String.valueOf(season.missions().size()),
                "rewards", String.valueOf(season.rewardCount()),
                "season", season.id());
    }

    private void validate(CommandSender sender) {
        ValidationResult result = plugin.validateFiles();
        if (result.hasErrors()) {
            plugin.messages().sendPrefixed(sender, "validate-issues", "issues", result.describe());
            return;
        }
        Season season = plugin.seasons().active();
        plugin.messages().sendPrefixed(sender, "validate-ok",
                "season", season == null ? "?" : season.id(),
                "missions", season == null ? "0" : String.valueOf(season.missions().size()),
                "rewards", season == null ? "0" : String.valueOf(season.rewardCount()));
        for (ValidationIssue warning : result.warnings()) {
            sender.sendMessage(dev.franprz.battlepass.util.Text.c("&eWarning: &7" + warning));
        }
    }

    private void season(CommandSender sender, String[] args) {
        if (args.length < 2) {
            plugin.messages().sendPrefixed(sender, "usage", "usage",
                    "/bp admin season <create|activate|list>");
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "create" -> {
                if (args.length < 3) {
                    plugin.messages().sendPrefixed(sender, "usage", "usage", "/bp admin season create <id> [name]");
                    return;
                }
                String id = args[2].toLowerCase(Locale.ROOT);
                String name = args.length > 3 ? String.join(" ", Arrays.copyOfRange(args, 3, args.length)) : id;
                try {
                    Season created = plugin.seasons().createSeason(id, name, plugin.settings());
                    if (created == null) {
                        sender.sendMessage(dev.franprz.battlepass.util.Text.c(
                                plugin.messages().raw("prefix") + "&cThat season already exists: " + id));
                        return;
                    }
                    plugin.messages().sendPrefixed(sender, "season-created", "id", created.id());
                } catch (IllegalArgumentException ex) {
                    sender.sendMessage(dev.franprz.battlepass.util.Text.c(
                            plugin.messages().raw("prefix") + "&c" + ex.getMessage()));
                }
            }
            case "activate" -> {
                if (args.length < 3) {
                    plugin.messages().sendPrefixed(sender, "usage", "usage", "/bp admin season activate <id>");
                    return;
                }
                if (plugin.seasons().setActive(args[2].toLowerCase(Locale.ROOT))) {
                    plugin.messages().sendPrefixed(sender, "season-activated", "id", args[2].toLowerCase(Locale.ROOT));
                } else {
                    plugin.messages().sendPrefixed(sender, "season-unknown", "id", args[2]);
                }
            }
            case "list" -> {
                String list = String.join(", ", plugin.seasons().seasons().keySet());
                plugin.messages().sendPrefixed(sender, "season-list", "seasons", list);
            }
            default -> plugin.messages().sendPrefixed(sender, "usage", "usage",
                    "/bp admin season <create|activate|list>");
        }
    }

    private void xp(CommandSender sender, String[] args) {
        if (args.length < 4) {
            plugin.messages().sendPrefixed(sender, "usage", "usage", "/bp admin xp <give|set> <player> <amount>");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[2]);
        if (target == null) {
            plugin.messages().sendPrefixed(sender, "unknown-player", "player", args[2]);
            return;
        }
        long amount = parseLong(args[3], -1L);
        if (amount < 0) {
            plugin.messages().sendPrefixed(sender, "invalid-amount");
            return;
        }
        PlayerProgress progress = plugin.progress().progress(target);
        if (progress == null) {
            plugin.messages().sendPrefixed(sender, "no-season");
            return;
        }
        if (args[1].equalsIgnoreCase("set")) {
            progress.setXp(amount);
            plugin.saveAsync(progress);
            plugin.gui().refresh(target);
        } else {
            plugin.progress().addRawXp(target, amount);
        }
        plugin.messages().sendPrefixed(sender, "xp-given",
                "amount", String.valueOf(amount), "player", target.getName());
    }

    private void level(CommandSender sender, String[] args) {
        if (args.length < 4 || !args[1].equalsIgnoreCase("set")) {
            plugin.messages().sendPrefixed(sender, "usage", "usage", "/bp admin level set <player> <level>");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[2]);
        if (target == null) {
            plugin.messages().sendPrefixed(sender, "unknown-player", "player", args[2]);
            return;
        }
        int level = parseInt(args[3], -1);
        LevelCurve curve = plugin.progress().curve();
        if (level < 1 || level > curve.maxLevel()) {
            plugin.messages().sendPrefixed(sender, "invalid-amount");
            return;
        }
        plugin.progress().setLevel(target, level);
        plugin.messages().sendPrefixed(sender, "level-set",
                "player", target.getName(), "level", String.valueOf(level));
    }

    private void premium(CommandSender sender, String[] args) {
        if (args.length < 3) {
            plugin.messages().sendPrefixed(sender, "usage", "usage", "/bp admin premium <give|take> <player>");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[2]);
        if (target == null) {
            plugin.messages().sendPrefixed(sender, "unknown-player", "player", args[2]);
            return;
        }
        Season season = plugin.seasons().active();
        if (season == null) {
            plugin.messages().sendPrefixed(sender, "no-season");
            return;
        }
        boolean give = args[1].equalsIgnoreCase("give");
        plugin.progress().setPremium(target.getUniqueId(), season.id(), give);
        plugin.messages().sendPrefixed(sender, give ? "premium-granted" : "premium-removed",
                "player", target.getName());
        plugin.gui().refresh(target);
    }

    private void reset(CommandSender sender, String[] args) {
        if (args.length < 2) {
            plugin.messages().sendPrefixed(sender, "usage", "usage", "/bp admin reset <player>");
            return;
        }
        Season season = plugin.seasons().active();
        if (season == null) {
            plugin.messages().sendPrefixed(sender, "no-season");
            return;
        }
        Player online = Bukkit.getPlayerExact(args[1]);
        UUID uuid = online != null ? online.getUniqueId() : offlineUuid(args[1]);
        if (uuid == null) {
            plugin.messages().sendPrefixed(sender, "unknown-player", "player", args[1]);
            return;
        }
        plugin.progress().reset(uuid, season.id());
        plugin.messages().sendPrefixed(sender, "progress-reset", "player", args[1]);
        if (online != null) {
            plugin.gui().refresh(online);
        }
    }

    @SuppressWarnings("deprecation")
    private UUID offlineUuid(String name) {
        OfflinePlayer offline = Bukkit.getOfflinePlayerIfCached(name);
        return offline == null ? null : offline.getUniqueId();
    }

    private void withPlayer(CommandSender sender, java.util.function.Consumer<Player> action) {
        if (!(sender instanceof Player player)) {
            plugin.messages().sendPrefixed(sender, "player-only");
            return;
        }
        if (!player.hasPermission("battlepass.use")) {
            plugin.messages().sendPrefixed(sender, "no-permission");
            return;
        }
        action.accept(player);
    }

    private static int parseInt(String raw, int fallback) {
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static long parseLong(String raw, long fallback) {
        try {
            return Long.parseLong(raw);
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> options = new ArrayList<>();
        if (args.length == 1) {
            options.addAll(List.of("menu", "missions", "rewards", "claim", "premium", "help"));
            if (sender.hasPermission("battlepass.admin")) {
                options.add("admin");
            }
            return filter(options, args[0]);
        }
        if (!args[0].equalsIgnoreCase("admin")) {
            if (args[0].equalsIgnoreCase("rewards") && args.length == 2) {
                return filter(List.of("free", "premium"), args[1]);
            }
            if (args[0].equalsIgnoreCase("claim") && args.length == 3) {
                return filter(List.of("free", "premium"), args[2]);
            }
            return List.of();
        }
        if (!sender.hasPermission("battlepass.admin")) {
            return List.of();
        }
        if (args.length == 2) {
            return filter(List.of("reload", "validate", "season", "xp", "level", "premium", "reset"), args[1]);
        }
        String group = args[1].toLowerCase(Locale.ROOT);
        if (group.equals("season") && args.length == 3) {
            return filter(List.of("create", "activate", "list"), args[2]);
        }
        if (group.equals("season") && args.length == 4 && args[2].equalsIgnoreCase("activate")) {
            return filter(new ArrayList<>(plugin.seasons().seasons().keySet()), args[3]);
        }
        if ((group.equals("xp") || group.equals("level") || group.equals("premium")) && args.length == 3) {
            if (group.equals("xp")) {
                return filter(List.of("give", "set"), args[2]);
            }
            if (group.equals("premium")) {
                return filter(List.of("give", "take"), args[2]);
            }
            return filter(List.of("set"), args[2]);
        }
        if (args.length == 4 && (group.equals("xp") || group.equals("level") || group.equals("premium"))) {
            return filter(onlineNames(), args[3]);
        }
        if (group.equals("reset") && args.length == 3) {
            return filter(onlineNames(), args[2]);
        }
        return List.of();
    }

    private static List<String> onlineNames() {
        return Bukkit.getOnlinePlayers().stream().map(Player::getName).collect(Collectors.toList());
    }

    private static List<String> filter(List<String> options, String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        return options.stream()
                .filter(option -> option.toLowerCase(Locale.ROOT).startsWith(lower))
                .collect(Collectors.toList());
    }
}
