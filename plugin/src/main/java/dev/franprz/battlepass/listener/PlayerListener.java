package dev.franprz.battlepass.listener;

import dev.franprz.battlepass.BattlePassPlugin;
import dev.franprz.battlepass.model.PlayerProgress;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/** Loads progress on join and saves it on quit. */
public final class PlayerListener implements Listener {

    private final BattlePassPlugin plugin;

    public PlayerListener(BattlePassPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        PlayerProgress progress = plugin.progress().progress(event.getPlayer());
        if (progress != null) {
            plugin.progress().ensureResets(progress);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.progress().unload(event.getPlayer().getUniqueId());
    }
}
