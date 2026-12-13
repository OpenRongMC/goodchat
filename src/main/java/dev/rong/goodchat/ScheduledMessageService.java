package dev.rong.goodchat;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

/** 定时 / 轮播全服或频道提示消息。支持聊天与 /title 屏幕显示。 */
public final class ScheduledMessageService {
    private final GoodChatPlugin plugin;
    private final List<ScheduledTask> tasks = new ArrayList<>();

    public ScheduledMessageService(GoodChatPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        if (!plugin.settings().scheduledEnabled()) {
            return;
        }
        List<Settings.ScheduledMessage> messages = plugin.runtime() == null
                ? plugin.settings().scheduledMessages()
                : plugin.runtime().effectiveScheduledMessages();
        for (Settings.ScheduledMessage msg : messages) {
            scheduleOne(msg);
        }
        for (Settings.ScheduledGroup group : plugin.settings().scheduledGroups()) {
            scheduleGroup(group);
        }
        if (!tasks.isEmpty()) {
            plugin.getLogger().info("定时消息已启动: " + tasks.size() + " 个任务");
        }
    }

    public void stop() {
        for (ScheduledTask task : tasks) {
            FoliaTasks.cancel(task);
        }
        tasks.clear();
    }

    private void scheduleOne(Settings.ScheduledMessage msg) {
        if (msg.lines().isEmpty()) return;
        long interval = Math.max(20L, msg.intervalSeconds() * 20L);
        long delay = Math.max(20L, msg.delaySeconds() * 20L);
        AtomicInteger idx = new AtomicInteger();
        ScreenDisplay.Mode mode = ScreenDisplay.Mode.parse(msg.display());
        ScheduledTask task = FoliaTasks.runGlobalTimer(plugin, () -> {
            List<String> lines = msg.lines();
            String line;
            if (msg.random() && lines.size() > 1) {
                line = lines.get(ThreadLocalRandom.current().nextInt(lines.size()));
            } else {
                line = lines.get(Math.floorMod(idx.getAndIncrement(), lines.size()));
            }
            broadcast(line, msg.channel(), msg.permission(), msg.prefix(), mode);
        }, delay, interval);
        tasks.add(task);
    }

    private void scheduleGroup(Settings.ScheduledGroup group) {
        if (group.messages().isEmpty()) return;
        long interval = Math.max(20L, group.intervalSeconds() * 20L);
        long delay = Math.max(20L, group.delaySeconds() * 20L);
        AtomicInteger idx = new AtomicInteger();
        boolean random = "random".equalsIgnoreCase(group.mode());
        ScreenDisplay.Mode mode = ScreenDisplay.Mode.parse(group.display());
        ScheduledTask task = FoliaTasks.runGlobalTimer(plugin, () -> {
            List<String> lines = group.messages();
            String line;
            if (random && lines.size() > 1) {
                line = lines.get(ThreadLocalRandom.current().nextInt(lines.size()));
            } else {
                line = lines.get(Math.floorMod(idx.getAndIncrement(), lines.size()));
            }
            broadcast(line, group.channel(), group.permission(), group.prefix(), mode);
        }, delay, interval);
        tasks.add(task);
    }

    public void broadcast(String raw, String channel, String permission, String prefix) {
        broadcast(raw, channel, permission, prefix, ScreenDisplay.Mode.CHAT);
    }

    public void broadcast(String raw, String channel, String permission, String prefix, ScreenDisplay.Mode mode) {
        if (raw == null || raw.isBlank()) return;
        String body = raw;
        if (prefix != null && !prefix.isBlank()) {
            body = prefix + body;
        }
        ScreenDisplay.Mode display = mode == null ? ScreenDisplay.Mode.CHAT : mode;
        String channelId = channel == null ? "" : channel.trim().toLowerCase(Locale.ROOT);
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (permission != null && !permission.isBlank() && !Perms.has(player, permission)) {
                continue;
            }
            if (!channelId.isBlank()) {
                if (!plugin.channels().canHear(player, channelId, null)) {
                    continue;
                }
            }
            String text = Texts.applyPapi(player, Texts.applyVars(body, Map.of(
                    "player", player.getName(),
                    "nickname", plugin.nicknames().display(player, "scheduled"),
                    "server", plugin.settings().serverId(),
                    "online", String.valueOf(Bukkit.getOnlinePlayers().size()),
                    "title", plugin.titles().resolve(player).display()
            )));
            Component component = Texts.style(text);
            // 屏幕标题用去前缀的纯内容更清晰
            String plainTitle = Texts.applyPapi(player, Texts.applyVars(raw, Map.of(
                    "player", player.getName(),
                    "nickname", plugin.nicknames().display(player, "scheduled"),
                    "server", plugin.settings().serverId(),
                    "online", String.valueOf(Bukkit.getOnlinePlayers().size()),
                    "title", plugin.titles().resolve(player).display()
            )));
            Component titleMain = Texts.style(plainTitle);
            Component titleSub = Texts.style("<gray>" + plugin.settings().serverId());
            ScreenDisplay.send(player, display, component, titleMain, titleSub, component);
        }
        if (plugin.settings().scheduledLogConsole() && display.chat()) {
            Bukkit.getConsoleSender().sendMessage(Texts.style(
                    Texts.applyVars(body, Map.of("player", "CONSOLE", "nickname", "CONSOLE",
                            "server", plugin.settings().serverId(),
                            "online", String.valueOf(Bukkit.getOnlinePlayers().size()),
                            "title", ""))));
        }
    }

    /** 管理手动广播：/gchat broadcast [频道] <消息> */
    public void manual(org.bukkit.command.CommandSender sender, String channelOrEmpty, String message) {
        manual(sender, channelOrEmpty, message, ScreenDisplay.Mode.CHAT);
    }

    public void manual(org.bukkit.command.CommandSender sender, String channelOrEmpty, String message,
                       ScreenDisplay.Mode mode) {
        String prefix = plugin.settings().scheduledManualPrefix();
        broadcast(message, channelOrEmpty, "", prefix, mode);
        sender.sendMessage(Texts.style("<gray>已广播"
                + (channelOrEmpty == null || channelOrEmpty.isBlank() ? "" : " → " + channelOrEmpty)
                + " · " + (mode == null ? ScreenDisplay.Mode.CHAT : mode).label()));
    }
}
