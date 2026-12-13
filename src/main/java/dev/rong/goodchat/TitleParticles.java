package dev.rong.goodchat;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.Particle;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Lightweight, viewer-only particles for equipped and currently owned titles. */
public final class TitleParticles {
    private final GoodChatPlugin plugin;
    private ScheduledTask task;
    private long tick;

    public TitleParticles(GoodChatPlugin plugin) { this.plugin = plugin; }

    public void start() {
        stop();
        if (!plugin.getConfig().getBoolean("title-particles.enabled", false)) return;
        task = FoliaTasks.runGlobalTimer(plugin, this::pulse, 20L, 20L);
    }

    public void stop() {
        FoliaTasks.cancel(task);
        task = null;
    }

    private void pulse() {
        long currentTick = (tick += 20);
        ConfigurationSection definitions = plugin.getConfig().getConfigurationSection("title-particles.titles");
        if (definitions == null) return;
        int perPlayerLimit = Math.max(1, Math.min(100,
                plugin.getConfig().getInt("title-particles.max-particles-per-player-pulse", 40)));
        for (Player player : Bukkit.getOnlinePlayers()) {
            FoliaTasks.runEntity(plugin, player, () -> pulsePlayer(player, definitions, perPlayerLimit, currentTick));
        }
    }

    private void pulsePlayer(Player player, ConfigurationSection definitions, int perPlayerLimit, long currentTick) {
        if (player.isDead() || !player.isOnline()) return;
        var owned = plugin.storage().ownedTitles(player.getUniqueId());
        int remaining = perPlayerLimit;
        for (String id : plugin.storage().getEquippedTitles(player.getUniqueId())) {
            if (remaining <= 0) break;
            if (!owned.contains(id)) continue;
            ConfigurationSection row = definitions.getConfigurationSection(id);
            if (row == null || !row.getBoolean("enabled", true)) continue;
            List<Map<?, ?>> effects = new ArrayList<>(row.getMapList("effects"));
            if (effects.isEmpty()) effects = List.of(row.getValues(false));
            for (Map<?, ?> effect : effects.stream().limit(16).toList()) {
                if (remaining <= 0) break;
                if (!Boolean.parseBoolean(String.valueOf(effect.containsKey("enabled") ? effect.get("enabled") : true))) continue;
                int interval = Math.max(20, Math.min(1200, number(effect.get("interval-ticks"), 20)));
                if (currentTick % interval >= 20) continue;
                String name = String.valueOf(effect.containsKey("particle") ? effect.get("particle") : "HAPPY_VILLAGER")
                        .toUpperCase(Locale.ROOT);
                Particle particle;
                try { particle = Particle.valueOf(name); }
                catch (IllegalArgumentException invalid) { continue; }
                int count = Math.min(remaining, Math.max(1, Math.min(20, number(effect.get("count"), 2))));
                double offset = Math.max(0, Math.min(2, decimal(effect.get("offset"), 0.25)));
                double y = Math.max(-1, Math.min(3, decimal(effect.get("height"), 1)));
                try {
                    player.spawnParticle(particle, player.getLocation().add(0, y, 0), count,
                            offset, offset, offset, 0);
                    remaining -= count;
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
    }

    private static int number(Object value, int fallback) {
        try { return Integer.parseInt(String.valueOf(value)); }
        catch (NumberFormatException ignored) { return fallback; }
    }

    private static double decimal(Object value, double fallback) {
        try { return Double.parseDouble(String.valueOf(value)); }
        catch (NumberFormatException ignored) { return fallback; }
    }
}
