package dev.franprz.battlepass.gui;

import dev.franprz.battlepass.BattlePassPlugin;
import dev.franprz.battlepass.model.Mission;
import dev.franprz.battlepass.model.MissionType;
import dev.franprz.battlepass.model.PlayerProgress;
import dev.franprz.battlepass.model.Season;
import dev.franprz.battlepass.util.Items;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Every mission of the active season with live progress. */
public final class MissionsMenu extends Menu {

    private static final int PAGE_SIZE = 45;

    private final int page;

    public MissionsMenu(BattlePassPlugin plugin, Player viewer, int page) {
        super(plugin, viewer);
        this.page = page;
    }

    @Override
    public void build() {
        Season season = plugin.seasons().active();
        PlayerProgress progress = plugin.progress().progress(viewer);
        create(6, "&8Missions");
        if (season == null || progress == null) {
            inventory.setItem(22, Items.of(Material.BARRIER, "&cNo active season", List.of()));
            return;
        }
        plugin.progress().ensureResets(progress);

        List<Mission> missions = new ArrayList<>(season.missions().values());
        missions.sort(Comparator.comparingInt((Mission mission) -> mission.reset().ordinal()));
        int pages = Math.max(1, (int) Math.ceil(missions.size() / (double) PAGE_SIZE));
        int current = Math.max(0, Math.min(page, pages - 1));

        for (int index = 0; index < PAGE_SIZE; index++) {
            int missionIndex = current * PAGE_SIZE + index;
            if (missionIndex >= missions.size()) {
                break;
            }
            Mission mission = missions.get(missionIndex);
            PlayerProgress.MissionState state = progress.mission(mission.id());
            inventory.setItem(index, item(mission, state));
        }

        Material filler = Items.material(plugin.settings().fillMaterial(), Material.GRAY_STAINED_GLASS_PANE);
        for (int slot = PAGE_SIZE; slot < 54; slot++) {
            inventory.setItem(slot, Items.filler(filler));
        }
        inventory.setItem(45, current > 0 ? Items.of(Material.ARROW, "&ePrevious page", List.of()) : null);
        inventory.setItem(49, Items.of(Material.CHEST, "&6Rewards", List.of("&7Open the reward tracks")));
        inventory.setItem(53, current + 1 < pages ? Items.of(Material.ARROW, "&eNext page", List.of()) : null);
    }

    private org.bukkit.inventory.ItemStack item(Mission mission, PlayerProgress.MissionState state) {
        List<String> lore = new ArrayList<>();
        if (!mission.description().isBlank()) {
            lore.add("&7" + mission.description());
            lore.add("");
        }
        lore.add("&7Progress: &f" + Math.min(state.progress(), mission.amount()) + "&7/&f" + mission.amount());
        lore.add("&7Reward: &e" + mission.xp() + " XP");
        lore.add("&7Resets: &f" + pretty(mission.reset().name()));
        if (!mission.targets().isEmpty()) {
            lore.add("&7Targets: &f" + String.join(", ", mission.targets()));
        }
        lore.add("");
        lore.add(state.completed() ? "&aCompleted" : "&eIn progress");
        Material material = icon(mission.type());
        String name = (state.completed() ? "&a\u2714 " : "&f") + mission.name();
        return Items.of(material, name, lore);
    }

    private static String pretty(String value) {
        String lower = value.toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    private static Material icon(MissionType type) {
        return switch (type) {
            case BLOCK_BREAK -> Material.IRON_PICKAXE;
            case BLOCK_PLACE -> Material.BRICKS;
            case MOB_KILL -> Material.IRON_SWORD;
            case FISH_CATCH -> Material.FISHING_ROD;
            case CRAFT -> Material.CRAFTING_TABLE;
            case SMELT -> Material.FURNACE;
            case PLAY_TIME -> Material.CLOCK;
            case ENCHANT -> Material.ENCHANTING_TABLE;
            case TAME -> Material.BONE;
            case BREED -> Material.WHEAT;
        };
    }

    @Override
    public void onClick(int slot, ClickType clickType) {
        if (slot == 45) {
            plugin.gui().openMissions(viewer, Math.max(0, page - 1));
            return;
        }
        if (slot == 49) {
            plugin.gui().openRewards(viewer, dev.franprz.battlepass.model.Track.FREE, 0);
            return;
        }
        if (slot == 53) {
            plugin.gui().openMissions(viewer, page + 1);
        }
    }
}
