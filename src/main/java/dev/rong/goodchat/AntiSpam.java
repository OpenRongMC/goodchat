package dev.rong.goodchat;

import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.ArrayDeque;
import java.util.Deque;
import org.bukkit.Bukkit;

public final class AntiSpam {
    private final GoodChatPlugin plugin;
    private final Map<UUID, Long> lastAt = new ConcurrentHashMap<>();
    private final Map<UUID, String> lastMsg = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> repeat = new ConcurrentHashMap<>();
    private final Map<UUID, Deque<Long>> violations = new ConcurrentHashMap<>();

    public AntiSpam(GoodChatPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean blocked(Player player, String message) {
        if (!plugin.settings().antiSpamEnabled() || Perms.has(player, "goodchat.bypass.spam")) {
            return false;
        }
        UUID id = player.getUniqueId();
        long now = System.currentTimeMillis();
        Long prev = lastAt.get(id);
        if (plugin.getConfig().getBoolean("anti-spam.interval.enabled", true)
                && prev != null && now - prev < plugin.getConfig().getLong("anti-spam.interval.min-ms", plugin.settings().antiSpamIntervalMs())) {
            violation(player, now);
            return true;
        }
        if (plugin.getConfig().getBoolean("anti-spam.repeat.enabled", plugin.settings().antiSpamSimilar())) {
            String last = lastMsg.get(id);
            if (last != null && last.equalsIgnoreCase(message)) {
                int n = repeat.getOrDefault(id, 0) + 1;
                repeat.put(id, n);
                if (n >= Math.max(2, plugin.getConfig().getInt("anti-spam.repeat.max-count", plugin.settings().antiSpamMaxRepeat()))) {
                    violation(player, now);
                    return true;
                }
            } else {
                repeat.put(id, 1);
            }
        }
        lastAt.put(id, now);
        lastMsg.put(id, message);
        return false;
    }

    private void violation(Player player, long now) {
        var config = plugin.getConfig();
        if (!config.getBoolean("anti-spam.violations.enabled", true)) return;
        int window = Math.max(1, config.getInt("anti-spam.violations.window-seconds", 60));
        int threshold = Math.max(1, config.getInt("anti-spam.violations.threshold", 5));
        Deque<Long> queue = violations.computeIfAbsent(player.getUniqueId(), ignored -> new ArrayDeque<>());
        int count;
        synchronized (queue) {
            while (!queue.isEmpty() && queue.peekFirst() < now - window * 1000L) queue.removeFirst();
            queue.addLast(now);
            count = queue.size();
            if (count >= threshold) queue.clear();
        }
        if (config.getBoolean("anti-spam.violations.notify", true))
            player.sendMessage(Texts.style("<yellow>刷屏违规 " + count + "/" + threshold));
        if (count < threshold) return;
        String command = config.getString("anti-spam.violations.command", "mute %player% 5m 刷屏")
                .replace("%player%", player.getName()).replace("%uuid%", player.getUniqueId().toString()).trim();
        if (command.startsWith("/")) command = command.substring(1);
        final String finalCmd = command;
        if (!finalCmd.isBlank() && config.getBoolean("anti-spam.violations.execute-on-server", true)) {
            FoliaTasks.runGlobal(plugin, () -> {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), finalCmd);
                plugin.getLogger().info("刷屏累计处置: " + player.getName() + " -> /" + finalCmd);
            });
        } else if (!finalCmd.isBlank()) {
            plugin.getLogger().info("刷屏累计达到阈值，但服务端处置开关已关闭: " + player.getName());
        }
    }

    public void onQuit(UUID id) {
        if (id == null) return;
        lastAt.remove(id);
        lastMsg.remove(id);
        repeat.remove(id);
        violations.remove(id);
    }
}
