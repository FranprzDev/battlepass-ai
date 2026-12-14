package dev.franprz.battlepass.gui;

import dev.franprz.battlepass.BattlePassPlugin;
import dev.franprz.battlepass.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/** Base class for every chest menu: it owns the inventory and the click routing. */
public abstract class Menu implements InventoryHolder {

    protected final BattlePassPlugin plugin;
    protected final Player viewer;
    protected Inventory inventory;

    protected Menu(BattlePassPlugin plugin, Player viewer) {
        this.plugin = plugin;
        this.viewer = viewer;
    }

    protected void create(int rows, String title) {
        this.inventory = Bukkit.createInventory(this, rows * 9, Text.c(title));
    }

    /** Rebuilds every slot. Safe to call while the inventory is open. */
    public abstract void build();

    public void open() {
        build();
        viewer.openInventory(inventory);
    }

    public void onClick(int slot, ClickType clickType) {
        // menus override when they have buttons
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
