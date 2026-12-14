package dev.franprz.battlepass.service;

import dev.franprz.battlepass.BattlePassPlugin;
import dev.franprz.battlepass.model.Reward;
import dev.franprz.battlepass.util.Items;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.permissions.PermissionAttachment;

import java.util.Map;
import java.util.logging.Level;

/** Applies one reward to a player. */
public final class RewardService {

    private final BattlePassPlugin plugin;

    public RewardService(BattlePassPlugin plugin) {
        this.plugin = plugin;
    }

    /** Whether this reward can be applied right now. Checked before claiming so nothing is half granted. */
    public boolean canGrant(Reward reward) {
        return switch (reward.type()) {
            case ITEM -> Material.matchMaterial(reward.material()) != null;
            case COMMAND -> true;
            case PERMISSION -> true;
            case MONEY -> plugin.vault().available();
        };
    }

    public boolean grant(Player player, Reward reward) {
        return switch (reward.type()) {
            case ITEM -> grantItem(player, reward);
            case COMMAND -> grantCommand(player, reward);
            case PERMISSION -> grantPermission(player, reward);
            case MONEY -> plugin.vault().deposit(player, reward.amount());
        };
    }

    private boolean grantItem(Player player, Reward reward) {
        Material material = Material.matchMaterial(reward.material());
        if (material == null) {
            plugin.getLogger().warning("Unknown material in reward: " + reward.material());
            return false;
        }
        ItemStack stack = new ItemStack(material, Math.max(1, Math.min(material.getMaxStackSize(), reward.amount())));
        int remaining = reward.amount();
        while (remaining > 0) {
            int batch = Math.min(material.getMaxStackSize(), remaining);
            ItemStack part = stack.clone();
            part.setAmount(batch);
            Map<Integer, ItemStack> leftovers = player.getInventory().addItem(part);
            for (ItemStack leftover : leftovers.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), leftover);
            }
            remaining -= batch;
        }
        return true;
    }

    private boolean grantCommand(Player player, Reward reward) {
        String command = reward.command().replace("{player}", player.getName());
        try {
            if (reward.runner() == Reward.Runner.PLAYER) {
                return player.performCommand(command);
            }
            return Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
        } catch (Throwable ex) {
            plugin.getLogger().log(Level.WARNING, "Reward command failed: " + command, ex);
            return false;
        }
    }

    private boolean grantPermission(Player player, Reward reward) {
        String permission = reward.permission();
        boolean luckPerms = Bukkit.getPluginManager().getPlugin("LuckPerms") != null;
        if (luckPerms) {
            String command;
            if (reward.durationDays() > 0) {
                command = "lp user " + player.getName() + " permission settemp " + permission
                        + " true " + reward.durationDays() + "d";
            } else {
                command = "lp user " + player.getName() + " permission set " + permission + " true";
            }
            try {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
                return true;
            } catch (Throwable ex) {
                plugin.getLogger().log(Level.WARNING, "LuckPerms command failed: " + command, ex);
            }
        }
        // Without LuckPerms the permission only lasts for this session; say so instead of failing silently.
        PermissionAttachment attachment = player.addAttachment(plugin, permission, true);
        plugin.sessionPermissions().put(player.getUniqueId() + ":" + permission, attachment);
        plugin.getLogger().warning("LuckPerms not installed: granted '" + permission + "' to " + player.getName()
                + " for this session only.");
        return true;
    }

    /** Human readable line for the GUI. */
    public String describe(Reward reward) {
        return switch (reward.type()) {
            case ITEM -> "&f" + reward.amount() + "x &e" + pretty(reward.material());
            case COMMAND -> "&7command &f" + reward.command();
            case PERMISSION -> "&d" + reward.permission()
                    + (reward.durationDays() > 0 ? " &7(" + reward.durationDays() + "d)" : "");
            case MONEY -> "&a" + plugin.vault().format(reward.amount());
        };
    }

    private static String pretty(String material) {
        if (material == null) {
            return "?";
        }
        String lower = material.toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    /** Material used to draw a reward in the GUI. */
    public Material icon(Reward reward) {
        return switch (reward.type()) {
            case ITEM -> Items.material(reward.material(), Material.CHEST);
            case COMMAND -> Material.COMMAND_BLOCK;
            case PERMISSION -> Material.NAME_TAG;
            case MONEY -> Material.GOLD_INGOT;
        };
    }
}
