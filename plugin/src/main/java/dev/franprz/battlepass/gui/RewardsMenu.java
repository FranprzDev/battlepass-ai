package dev.franprz.battlepass.gui;

import dev.franprz.battlepass.BattlePassPlugin;
import dev.franprz.battlepass.leveling.LevelCurve;
import dev.franprz.battlepass.model.PlayerProgress;
import dev.franprz.battlepass.model.Reward;
import dev.franprz.battlepass.model.Season;
import dev.franprz.battlepass.model.Track;
import dev.franprz.battlepass.service.ProgressService;
import dev.franprz.battlepass.util.Items;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import java.util.ArrayList;
import java.util.List;

/** One reward track, one page of levels. Click a level to claim it. */
public final class RewardsMenu extends Menu {

    private static final int PAGE_SIZE = 45;

    private final Track track;
    private final int page;

    public RewardsMenu(BattlePassPlugin plugin, Player viewer, Track track, int page) {
        super(plugin, viewer);
        this.track = track;
        this.page = page;
    }

    @Override
    public void build() {
        Season season = plugin.seasons().active();
        PlayerProgress progress = plugin.progress().progress(viewer);
        create(6, "&8" + (track == Track.PREMIUM ? "Premium" : "Free") + " rewards");
        if (season == null || progress == null) {
            inventory.setItem(22, Items.of(Material.BARRIER, "&cNo active season", List.of()));
            return;
        }
        LevelCurve curve = season.leveling().toCurve();
        int maxLevel = curve.maxLevel();
        int pages = Math.max(1, (int) Math.ceil(maxLevel / (double) PAGE_SIZE));
        int current = Math.max(0, Math.min(page, pages - 1));
        int playerLevel = curve.levelForXp(progress.xp());
        boolean premiumUnlocked = plugin.progress().hasPremium(viewer, progress);

        for (int index = 0; index < PAGE_SIZE; index++) {
            int level = current * PAGE_SIZE + index + 1;
            if (level > maxLevel) {
                break;
            }
            inventory.setItem(index, item(season, progress, level, playerLevel, premiumUnlocked));
        }

        Material filler = Items.material(plugin.settings().fillMaterial(), Material.GRAY_STAINED_GLASS_PANE);
        for (int slot = PAGE_SIZE; slot < 54; slot++) {
            inventory.setItem(slot, Items.filler(filler));
        }
        inventory.setItem(45, current > 0 ? Items.of(Material.ARROW, "&ePrevious page", List.of()) : null);
        inventory.setItem(48, Items.of(Material.BOOK, "&7Switch track",
                List.of("&7Current: &f" + pretty(track.name()),
                        "&7Click to see the " + (track == Track.PREMIUM ? "free" : "premium") + " track")));
        inventory.setItem(49, Items.of(track == Track.PREMIUM ? Material.ENDER_CHEST : Material.CHEST,
                track == Track.PREMIUM ? "&dPremium track" : "&6Free track",
                List.of("&7Level &f" + playerLevel + "&7/&f" + maxLevel,
                        premiumUnlocked ? "&aPremium unlocked" : "&cPremium locked")));
        inventory.setItem(53, current + 1 < pages ? Items.of(Material.ARROW, "&eNext page", List.of()) : null);
    }

    private org.bukkit.inventory.ItemStack item(Season season, PlayerProgress progress, int level,
                                                int playerLevel, boolean premiumUnlocked) {
        List<Reward> rewards = season.rewards(track, level);
        List<String> lore = new ArrayList<>();
        boolean claimed = progress.claimed(track).contains(level);
        boolean unlocked = level <= playerLevel && (track == Track.FREE || premiumUnlocked);

        lore.add(claimed ? "&aClaimed" : unlocked ? "&eClick to claim" : level > playerLevel
                ? "&cReach level " + level : "&cPremium track locked");
        lore.add("");
        if (rewards.isEmpty()) {
            lore.add("&8No rewards at this level");
        } else {
            for (Reward reward : rewards) {
                lore.add("&8- " + plugin.rewards().describe(reward));
            }
        }
        Material material = rewards.isEmpty() ? Material.GRAY_DYE : plugin.rewards().icon(rewards.get(0));
        String color = claimed ? "&a" : unlocked ? "&e" : "&7";
        return Items.of(material, color + "Level " + level, lore);
    }

    private static String pretty(String value) {
        String lower = value.toLowerCase(java.util.Locale.ROOT);
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    @Override
    public void onClick(int slot, ClickType clickType) {
        if (slot == 45) {
            plugin.gui().openRewards(viewer, track, Math.max(0, page - 1));
            return;
        }
        if (slot == 48) {
            plugin.gui().openRewards(viewer, track == Track.PREMIUM ? Track.FREE : Track.PREMIUM, page);
            return;
        }
        if (slot == 53) {
            plugin.gui().openRewards(viewer, track, page + 1);
            return;
        }
        if (slot >= PAGE_SIZE) {
            return;
        }
        int level = page * PAGE_SIZE + slot + 1;
        ProgressService.ClaimResult result = plugin.progress().claim(viewer, level, track);
        switch (result) {
            case OK -> viewer.playSound(viewer.getLocation(), org.bukkit.Sound.ENTITY_PLAYER_LEVELUP, 0.6F, 1.6F);
            case LOCKED -> plugin.messages().sendPrefixed(viewer, "level-locked", "level", String.valueOf(level));
            case PREMIUM_LOCKED -> plugin.messages().sendPrefixed(viewer, "premium-locked");
            case ALREADY_CLAIMED -> plugin.messages().sendPrefixed(viewer, "already-claimed");
            case NO_REWARDS -> plugin.messages().sendPrefixed(viewer, "no-rewards");
            case UNAVAILABLE -> plugin.messages().sendPrefixed(viewer, "reward-unavailable");
            case INVALID_LEVEL -> {
            }
        }
        build();
    }
}
