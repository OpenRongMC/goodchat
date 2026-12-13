package dev.rong.goodchat;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;

import java.util.concurrent.TimeUnit;

/**
 * Paper & Folia dual-compatible scheduler helper.
 * Uses Paper's Folia scheduler APIs which work natively on both Paper and Folia.
 */
public final class FoliaTasks {
    private FoliaTasks() {
    }

    public static ScheduledTask runGlobal(Plugin plugin, Runnable action) {
        return Bukkit.getGlobalRegionScheduler().run(plugin, task -> action.run());
    }

    public static ScheduledTask runGlobalDelayed(Plugin plugin, Runnable action, long delayTicks) {
        return Bukkit.getGlobalRegionScheduler().runDelayed(plugin, task -> action.run(), Math.max(1L, delayTicks));
    }

    public static ScheduledTask runGlobalTimer(Plugin plugin, Runnable action, long delayTicks, long periodTicks) {
        return Bukkit.getGlobalRegionScheduler().runAtFixedRate(
                plugin, task -> action.run(), Math.max(1L, delayTicks), Math.max(1L, periodTicks));
    }

    public static ScheduledTask runAsync(Plugin plugin, Runnable action) {
        return Bukkit.getAsyncScheduler().runNow(plugin, task -> action.run());
    }

    public static ScheduledTask runAsyncDelayed(Plugin plugin, Runnable action, long delayMillis) {
        return Bukkit.getAsyncScheduler().runDelayed(
                plugin, task -> action.run(), Math.max(1L, delayMillis), TimeUnit.MILLISECONDS);
    }

    public static ScheduledTask runAsyncTimer(Plugin plugin, Runnable action, long delayMillis, long periodMillis) {
        return Bukkit.getAsyncScheduler().runAtFixedRate(
                plugin, task -> action.run(), Math.max(1L, delayMillis), Math.max(50L, periodMillis), TimeUnit.MILLISECONDS);
    }

    public static ScheduledTask runEntity(Plugin plugin, Entity entity, Runnable action) {
        if (entity == null || !entity.isValid()) return null;
        return entity.getScheduler().run(plugin, task -> action.run(), null);
    }

    public static ScheduledTask runEntityDelayed(Plugin plugin, Entity entity, Runnable action, long delayTicks) {
        if (entity == null || !entity.isValid()) return null;
        return entity.getScheduler().runDelayed(plugin, task -> action.run(), null, Math.max(1L, delayTicks));
    }

    public static ScheduledTask runRegion(Plugin plugin, Location location, Runnable action) {
        if (location == null || location.getWorld() == null) return null;
        return Bukkit.getRegionScheduler().run(plugin, location, task -> action.run());
    }

    public static void cancel(ScheduledTask task) {
        if (task != null) {
            try {
                task.cancel();
            } catch (Throwable ignored) {
            }
        }
    }
}
