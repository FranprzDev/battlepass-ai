package dev.franprz.battlepass.listener;

import dev.franprz.battlepass.BattlePassPlugin;

/** Runs once a minute: playtime XP and PLAY_TIME missions. */
public final class PlaytimeTask implements Runnable {

    private final BattlePassPlugin plugin;

    public PlaytimeTask(BattlePassPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void run() {
        try {
            plugin.progress().tickPlaytime();
        } catch (Throwable ex) {
            plugin.getLogger().warning("Playtime tick failed: " + ex.getMessage());
        }
    }
}
