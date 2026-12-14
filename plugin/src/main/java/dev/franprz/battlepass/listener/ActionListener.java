package dev.franprz.battlepass.listener;

import dev.franprz.battlepass.BattlePassPlugin;
import dev.franprz.battlepass.config.ActionXp;
import dev.franprz.battlepass.model.MissionType;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTameEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.FurnaceExtractEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;

/** Feeds gameplay events into mission progress and action XP. */
public final class ActionListener implements Listener {

    private final BattlePassPlugin plugin;

    public ActionListener(BattlePassPlugin plugin) {
        this.plugin = plugin;
    }

    private boolean active(Player player) {
        return player != null && player.isOnline() && player.hasPermission("battlepass.use");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        if (!active(event.getPlayer())) {
            return;
        }
        plugin.progress().handleAction(event.getPlayer(), MissionType.BLOCK_BREAK,
                event.getBlock().getType().name(), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (!active(event.getPlayer())) {
            return;
        }
        plugin.progress().handleAction(event.getPlayer(), MissionType.BLOCK_PLACE,
                event.getBlock().getType().name(), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntityDeath(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (!active(killer)) {
            return;
        }
        ActionXp settings = plugin.settings().action("mob-kill");
        if (settings != null && settings.hostileOnly() && !(event.getEntity() instanceof Enemy)) {
            return;
        }
        plugin.progress().handleAction(killer, MissionType.MOB_KILL, event.getEntityType().name(), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        if (event.getState() != PlayerFishEvent.State.CAUGHT_FISH || !active(event.getPlayer())) {
            return;
        }
        plugin.progress().handleAction(event.getPlayer(), MissionType.FISH_CATCH, null, 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCraft(CraftItemEvent event) {
        if (!(event.getWhoClicked() instanceof Player player) || !active(player)) {
            return;
        }
        Recipe recipe = event.getRecipe();
        if (recipe == null) {
            return;
        }
        ItemStack result = recipe.getResult();
        if (result == null || result.getType().isAir()) {
            return;
        }
        plugin.progress().handleAction(player, MissionType.CRAFT, result.getType().name(), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSmelt(FurnaceExtractEvent event) {
        if (!active(event.getPlayer())) {
            return;
        }
        int amount = Math.max(1, event.getItemAmount());
        plugin.progress().handleAction(event.getPlayer(), MissionType.SMELT, event.getItemType().name(), amount);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEnchant(EnchantItemEvent event) {
        if (!active(event.getEnchanter())) {
            return;
        }
        plugin.progress().handleAction(event.getEnchanter(), MissionType.ENCHANT, null, 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTame(EntityTameEvent event) {
        if (!(event.getOwner() instanceof Player player) || !active(player)) {
            return;
        }
        plugin.progress().handleAction(player, MissionType.TAME, event.getEntityType().name(), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreed(EntityBreedEvent event) {
        if (!(event.getBreeder() instanceof Player player) || !active(player)) {
            return;
        }
        plugin.progress().handleAction(player, MissionType.BREED, event.getEntityType().name(), 1);
    }
}
