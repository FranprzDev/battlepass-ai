package dev.franprz.battlepass.gui;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.InventoryHolder;

/** Routes clicks inside BattlePass menus and stops items from being taken out. */
public final class MenuListener implements Listener {

    private final GuiManager gui;

    public MenuListener(GuiManager gui) {
        this.gui = gui;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = false)
    public void onClick(InventoryClickEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (!(holder instanceof Menu menu)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof org.bukkit.entity.Player player)) {
            return;
        }
        if (event.getClickedInventory() == null
                || event.getClickedInventory().getHolder() != menu) {
            return;
        }
        menu.onClick(event.getRawSlot(), event.getClick());
        event.setResult(InventoryClickEvent.Result.DENY);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = false)
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof Menu) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof Menu
                && event.getPlayer() instanceof org.bukkit.entity.Player player) {
            gui.forget(player);
        }
    }
}
