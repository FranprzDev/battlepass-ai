package dev.franprz.battlepass.util;

import org.bukkit.Material;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;
import java.util.Locale;

/** Item construction helpers shared by every menu. */
public final class Items {

    private Items() {
    }

    public static ItemStack of(Material material, String name, List<String> lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(Text.c(name));
            if (!lore.isEmpty()) {
                meta.lore(Text.lore(lore));
            }
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    public static ItemStack of(Material material, String name, List<String> lore, int amount) {
        ItemStack stack = of(material, name, lore);
        stack.setAmount(Math.max(1, Math.min(64, amount)));
        return stack;
    }

    public static ItemStack filler(Material material) {
        return of(material, " ", List.of());
    }

    /** Resolves a material name, falling back to {@code fallback} when the server does not know it. */
    public static Material material(String name, Material fallback) {
        if (name == null || name.isBlank()) {
            return fallback;
        }
        Material material = Material.matchMaterial(name.trim().toUpperCase(Locale.ROOT));
        return material == null ? fallback : material;
    }
}
