package dev.franprz.battlepass.service;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.lang.reflect.Method;

/**
 * Optional Vault economy access.
 *
 * <p>Vault is a soft dependency, so it is reached through reflection: the plugin compiles and runs
 * with or without it, and money rewards simply report as unavailable when no economy is installed.</p>
 */
public final class VaultHook {

    private Object economy;
    private Method depositPlayer;
    private Method format;

    @SuppressWarnings({"unchecked", "rawtypes"})
    public void init() {
        if (Bukkit.getPluginManager().getPlugin("Vault") == null) {
            return;
        }
        try {
            Class<?> economyClass = Class.forName("net.milkbowl.vault.economy.Economy");
            RegisteredServiceProvider provider = Bukkit.getServicesManager().getRegistration((Class) economyClass);
            if (provider == null) {
                return;
            }
            this.economy = provider.getProvider();
            this.depositPlayer = economyClass.getMethod("depositPlayer", OfflinePlayer.class, double.class);
            this.format = economyClass.getMethod("format", double.class);
        } catch (Throwable ignored) {
            this.economy = null;
        }
    }

    public boolean available() {
        return economy != null && depositPlayer != null;
    }

    public boolean deposit(OfflinePlayer player, double amount) {
        if (!available()) {
            return false;
        }
        try {
            depositPlayer.invoke(economy, player, amount);
            return true;
        } catch (Throwable ex) {
            return false;
        }
    }

    public String format(double amount) {
        if (economy == null || format == null) {
            return String.valueOf(amount);
        }
        try {
            return String.valueOf(format.invoke(economy, amount));
        } catch (Throwable ex) {
            return String.valueOf(amount);
        }
    }
}
