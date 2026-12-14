package dev.franprz.battlepass.gui;

import dev.franprz.battlepass.BattlePassPlugin;
import dev.franprz.battlepass.leveling.LevelCurve;
import dev.franprz.battlepass.model.PlayerProgress;
import dev.franprz.battlepass.model.Season;
import dev.franprz.battlepass.util.Items;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import java.util.ArrayList;
import java.util.List;

/** Landing menu: level, XP bar and the buttons that lead everywhere else. */
public final class MainMenu extends Menu {

    public MainMenu(BattlePassPlugin plugin, Player viewer) {
        super(plugin, viewer);
    }

    @Override
    public void build() {
        Season season = plugin.seasons().active();
        PlayerProgress progress = plugin.progress().progress(viewer);
        if (season == null || progress == null) {
            create(3, "&8Battle Pass");
            inventory.setItem(13, Items.of(Material.BARRIER, "&cNo active season", List.of()));
            return;
        }
        LevelCurve curve = season.leveling().toCurve();
        int level = curve.levelForXp(progress.xp());
        long into = curve.xpIntoLevel(progress.xp());
        long size = curve.levelSize(progress.xp());
        String title = plugin.settings().guiTitle().replace("{season}", season.name());
        create(plugin.settings().guiRows(), title);
        fill();

        List<String> playerLore = new ArrayList<>();
        playerLore.add("&7Level &e" + level + "&7/&e" + curve.maxLevel());
        playerLore.add("&7XP &f" + into + "&7/&f" + (size == 0 ? "MAX" : String.valueOf(size)));
        playerLore.add(progressBar(into, size));
        playerLore.add("&7Total XP &f" + progress.xp());
        playerLore.add("&7Missions done &f" + plugin.progress().completedMissions(progress, season)
                + "&7/&f" + season.missions().size());
        playerLore.add(plugin.progress().hasPremium(viewer, progress)
                ? "&6Premium track &aunlocked"
                : "&6Premium track &clocked");
        inventory.setItem(4, Items.of(Material.PLAYER_HEAD, "&6" + viewer.getName(), playerLore));

        inventory.setItem(20, Items.of(Material.WRITABLE_BOOK, "&eMissions",
                List.of("&7Daily, weekly and seasonal missions.", "", "&aClick to open")));
        inventory.setItem(22, Items.of(Material.CHEST, "&6Free rewards",
                List.of("&7Claim your free track rewards.", "", "&aClick to open")));
        inventory.setItem(24, Items.of(Material.ENDER_CHEST, "&dPremium rewards",
                List.of("&7The premium track.", "", "&aClick to open")));
        inventory.setItem(40, Items.of(Material.BARRIER, "&cClose", List.of()));
        inventory.setItem(49, Items.of(Material.NETHER_STAR, "&b" + season.name(),
                List.of("&7Season id: &f" + season.id(),
                        "&7Ends: &f" + (season.endsAt() == null ? "never" : season.endsAt()),
                        "&7Levels: &f1 - " + curve.maxLevel())));
    }

    private void fill() {
        Material material = Items.material(plugin.settings().fillMaterial(), Material.GRAY_STAINED_GLASS_PANE);
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            if (inventory.getItem(slot) == null) {
                inventory.setItem(slot, Items.filler(material));
            }
        }
    }

    static String progressBar(long current, long total) {
        int segments = 20;
        int filled = total <= 0 ? segments : (int) Math.round((double) current / total * segments);
        filled = Math.max(0, Math.min(segments, filled));
        StringBuilder bar = new StringBuilder("&8[");
        bar.append("&a");
        for (int index = 0; index < segments; index++) {
            if (index == filled) {
                bar.append("&7");
            }
            bar.append('|');
        }
        bar.append("&8]");
        return bar.toString();
    }

    @Override
    public void onClick(int slot, ClickType clickType) {
        switch (slot) {
            case 20 -> plugin.gui().openMissions(viewer);
            case 22 -> plugin.gui().openRewards(viewer, dev.franprz.battlepass.model.Track.FREE, 0);
            case 24 -> plugin.gui().openRewards(viewer, dev.franprz.battlepass.model.Track.PREMIUM, 0);
            case 40 -> viewer.closeInventory();
            default -> {
            }
        }
    }
}
