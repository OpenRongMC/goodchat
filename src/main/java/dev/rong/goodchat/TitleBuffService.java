package dev.rong.goodchat;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Refreshes short potion effects for equipped titles, preserving effects replaced by other plugins. */
public final class TitleBuffService {
    private final GoodChatPlugin plugin;
    private final Map<UUID, Map<PotionEffectType, Applied>> applied = new ConcurrentHashMap<>();
    private ScheduledTask task;

    public TitleBuffService(GoodChatPlugin plugin) { this.plugin = plugin; }

    public void start() {
        stop();
        if (!plugin.getConfig().getBoolean("title-buffs.enabled", false)) return;
        long ticks = Math.max(10, plugin.getConfig().getLong("title-buffs.refresh-ticks", 20));
        task = FoliaTasks.runGlobalTimer(plugin, this::refreshAll, 1L, ticks);
    }

    public void stop() {
        FoliaTasks.cancel(task);
        task = null;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (plugin.isEnabled()) FoliaTasks.runEntity(plugin, player, () -> clear(player));
            else clear(player);
        }
        applied.clear();
    }

    public void refreshAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            FoliaTasks.runEntity(plugin, player, () -> refresh(player));
        }
        applied.keySet().removeIf(uuid -> Bukkit.getPlayer(uuid) == null);
    }

    private void refresh(Player player) {
        if (!player.isOnline()) return;
        Map<PotionEffectType, Integer> wanted = new HashMap<>();
        for (String id : plugin.titles().equipped(player)) {
            if (plugin.titles().resolveDef(player, id) == null) continue;
            for (String spec : plugin.getConfig().getStringList("title-buffs.titles." + id + ".effects")) {
                String[] parts = spec.trim().split(":", 2);
                PotionEffectType type = PotionEffectType.getByName(parts[0].trim());
                if (type == null) { plugin.getLogger().warning("未知称号 BUFF: " + spec); continue; }
                try {
                    int level = parts.length == 2 ? Integer.parseInt(parts[1].trim()) : 1;
                    if (level < 1 || level > 256) throw new NumberFormatException();
                    wanted.merge(type, level - 1, Math::max);
                } catch (NumberFormatException ex) { plugin.getLogger().warning("称号 BUFF 等级无效: " + spec); }
            }
        }
        Map<PotionEffectType, Applied> mine = applied.computeIfAbsent(player.getUniqueId(), ignored -> new ConcurrentHashMap<>());
        for (var entry : Map.copyOf(mine).entrySet()) {
            if (!wanted.containsKey(entry.getKey()) || wanted.get(entry.getKey()) != entry.getValue().amplifier()) {
                removeOwned(player, entry.getKey(), entry.getValue());
                mine.remove(entry.getKey());
            }
        }
        int duration = Math.max(40, plugin.getConfig().getInt("title-buffs.duration-ticks", 80));
        for (var entry : wanted.entrySet()) {
            PotionEffectType type = entry.getKey();
            int amp = entry.getValue();
            PotionEffect current = player.getPotionEffect(type);
            Applied previous = mine.get(type);
            if (previous != null && !looksOwned(current, previous)) {
                mine.remove(type);
                previous = null;
            }
            if (previous == null && current != null && current.getAmplifier() >= amp && current.getDuration() > duration) continue;
            if (previous == null && current != null && current.getAmplifier() > amp) continue;
            PotionEffect displaced = previous == null ? current : previous.displaced();
            PotionEffect effect = new PotionEffect(type, duration, amp, true, false, true);
            if (player.addPotionEffect(effect, true)) mine.put(type, new Applied(amp, duration, displaced,
                    previous == null ? System.currentTimeMillis() : previous.since()));
        }
        if (mine.isEmpty()) applied.remove(player.getUniqueId());
    }

    private void clear(Player player) {
        Map<PotionEffectType, Applied> mine = applied.remove(player.getUniqueId());
        if (mine == null) return;
        for (var entry : mine.entrySet()) removeOwned(player, entry.getKey(), entry.getValue());
    }

    private void removeOwned(Player player, PotionEffectType type, Applied info) {
        PotionEffect current = player.getPotionEffect(type);
        if (!looksOwned(current, info)) return;
        player.removePotionEffect(type);
        PotionEffect old = info.displaced();
        if (old == null) return;
        int elapsed = (int) Math.min(Integer.MAX_VALUE, (System.currentTimeMillis() - info.since()) / 50);
        int left = old.getDuration() == Integer.MAX_VALUE ? Integer.MAX_VALUE : old.getDuration() - elapsed;
        if (left > 0) player.addPotionEffect(new PotionEffect(type, left, old.getAmplifier(),
                old.isAmbient(), old.hasParticles(), old.hasIcon()), true);
    }

    private static boolean looksOwned(PotionEffect current, Applied info) {
        return current != null && current.getAmplifier() == info.amplifier()
                && current.getDuration() <= info.duration() && current.isAmbient() && !current.hasParticles();
    }

    private record Applied(int amplifier, int duration, PotionEffect displaced, long since) {}
}
