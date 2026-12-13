package dev.rong.goodchat;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 违禁词违规累计：窗口内达到阈值后执行配置里的处置命令（如封禁）。
 * 注意：filter.enabled 或 filter.violations.enabled 关闭时完全不计数。
 */
public final class FilterViolations {
    private final GoodChatPlugin plugin;
    private final Map<UUID, Deque<Long>> hits = new ConcurrentHashMap<>();

    public FilterViolations(GoodChatPlugin plugin) {
        this.plugin = plugin;
    }

    public void record(CommandSender sender, String word) {
        Settings s = plugin.settings();
        if (!s.filterEnabled() || !s.filterViolationsEnabled()) {
            return;
        }
        if (!(sender instanceof Player player)) {
            return;
        }
        long now = System.currentTimeMillis();
        int windowSeconds = s.filterViolationWindowSeconds();
        Deque<Long> queue = hits.computeIfAbsent(player.getUniqueId(), key -> new ArrayDeque<>());
        int count;
        synchronized (queue) {
            if (windowSeconds > 0) {
                long cutoff = now - windowSeconds * 1000L;
                while (!queue.isEmpty() && queue.peekFirst() < cutoff) {
                    queue.pollFirst();
                }
            }
            queue.addLast(now);
            count = queue.size();
        }
        int threshold = s.filterViolationThreshold();
        if (count < threshold) {
            if (s.filterViolationNotify()) {
                player.sendMessage(Texts.style(Lang.get().get("msg.filter-warn-count",
                        "<gray>违禁词警告 <yellow>{0}<gray>/<yellow>{1}", count, threshold)));
            }
            return;
        }
        if (s.filterViolationResetOnPunish()) {
            reset(player.getUniqueId());
        }
        String template = s.filterViolationCommand();
        String cmd = template == null ? "" : template
                .replace("%player%", player.getName())
                .replace("%uuid%", player.getUniqueId().toString())
                .replace("%count%", String.valueOf(count))
                .replace("%word%", word == null ? "" : word)
                .replace("%server%", s.serverId())
                .trim();
        if (cmd.startsWith("/")) {
            cmd = cmd.substring(1).trim();
        }
        player.sendMessage(Texts.style(Lang.get().get("msg.filter-punished",
                "<red>多次发送违禁词，已执行处置")));
        if (cmd.isEmpty() || !plugin.getConfig().getBoolean("filter.violations.execute-on-server", true)) {
            if (!cmd.isEmpty()) plugin.getLogger().info("违禁词累计达到阈值，但服务端处置开关已关闭: " + player.getName());
            return;
        }
        final String finalCmd = cmd;
        final int total = count;
        FoliaTasks.runGlobal(plugin, () -> {
            try {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), finalCmd);
                plugin.getLogger().info("违禁词处置: " + player.getName()
                        + " 第 " + total + " 次触发 → /" + finalCmd);
            } catch (Throwable t) {
                plugin.getLogger().warning("违禁词处置命令失败: " + t.getMessage());
            }
        });
    }

    /** 当前窗口内的违规次数（会自动清理过期记录）。 */
    public int count(UUID id) {
        if (id == null) return 0;
        Deque<Long> queue = hits.get(id);
        if (queue == null) return 0;
        int windowSeconds = plugin.settings().filterViolationWindowSeconds();
        long cutoff = System.currentTimeMillis() - Math.max(0, windowSeconds) * 1000L;
        synchronized (queue) {
            if (windowSeconds > 0) {
                while (!queue.isEmpty() && queue.peekFirst() < cutoff) {
                    queue.pollFirst();
                }
            }
            return queue.size();
        }
    }

    public void reset(UUID id) {
        if (id != null) {
            hits.remove(id);
        }
    }

    public void resetAll() {
        hits.clear();
    }
}
