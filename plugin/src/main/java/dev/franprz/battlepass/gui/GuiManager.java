package dev.franprz.battlepass.gui;

import dev.franprz.battlepass.BattlePassPlugin;
import dev.franprz.battlepass.model.Track;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Opens menus and rebuilds whichever one a player currently has open. */
public final class GuiManager {

    private final BattlePassPlugin plugin;
    private final Map<UUID, Menu> open = new ConcurrentHashMap<>();

    public GuiManager(BattlePassPlugin plugin) {
        this.plugin = plugin;
    }

    public void openMain(Player player) {
        show(player, new MainMenu(plugin, player));
    }

    public void openMissions(Player player) {
        openMissions(player, 0);
    }

    public void openMissions(Player player, int page) {
        show(player, new MissionsMenu(plugin, player, page));
    }

    public void openRewards(Player player, Track track, int page) {
        show(player, new RewardsMenu(plugin, player, track, page));
    }

    private void show(Player player, Menu menu) {
        open.put(player.getUniqueId(), menu);
        menu.open();
    }

    public void forget(Player player) {
        open.remove(player.getUniqueId());
    }

    /** Rebuilds the open menu after progress changed, so numbers stay live. */
    public void refresh(Player player) {
        Menu menu = open.get(player.getUniqueId());
        if (menu == null) {
            return;
        }
        if (player.getOpenInventory().getTopInventory().getHolder() != menu) {
            open.remove(player.getUniqueId());
            return;
        }
        menu.build();
    }

    public Menu menu(Player player) {
        return open.get(player.getUniqueId());
    }
}
