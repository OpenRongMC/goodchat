package dev.rong.goodchat;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;

public final class EconomyHook {
    private final GoodChatPlugin plugin;
    private Object economy;

    public EconomyHook(GoodChatPlugin plugin) {
        this.plugin = plugin;
        hook();
    }

    private void hook() {
        if (!plugin.settings().economyEnabled()) return;
        if (Bukkit.getPluginManager().getPlugin("Vault") == null) return;
        try {
            Class<?> ecoClass = Class.forName("net.milkbowl.vault.economy.Economy");
            RegisteredServiceProvider<?> rsp = Bukkit.getServicesManager().getRegistration(ecoClass);
            if (rsp != null) economy = rsp.getProvider();
        } catch (Throwable ignored) {}
    }

    public boolean take(Player player, double amount) {
        if (amount <= 0 || economy == null) return true;
        try {
            Boolean has = (Boolean) economy.getClass().getMethod("has", org.bukkit.OfflinePlayer.class, double.class)
                    .invoke(economy, player, amount);
            if (has == null || !has) return false;
            Object response = economy.getClass().getMethod("withdrawPlayer", org.bukkit.OfflinePlayer.class, double.class)
                    .invoke(economy, player, amount);
            return Boolean.TRUE.equals(response.getClass().getMethod("transactionSuccess").invoke(response));
        } catch (Throwable t) {
            return false;
        }
    }

    public boolean available() { return economy != null; }

    public boolean refund(Player player, double amount) {
        if (amount <= 0) return true;
        if (economy == null) return false;
        try {
            Object response = economy.getClass().getMethod("depositPlayer", org.bukkit.OfflinePlayer.class, double.class)
                    .invoke(economy, player, amount);
            return Boolean.TRUE.equals(response.getClass().getMethod("transactionSuccess").invoke(response));
        } catch (Throwable failure) { return false; }
    }
}
