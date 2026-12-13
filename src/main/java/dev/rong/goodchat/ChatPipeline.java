package dev.rong.goodchat;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.HashSet;
import java.util.Set;

public final class ChatPipeline implements Listener {
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private final GoodChatPlugin plugin;

    public ChatPipeline(GoodChatPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        event.setCancelled(true);
        Player sender = event.getPlayer();
        String raw = PLAIN.serialize(event.message());
        FoliaTasks.runEntity(plugin, sender, () -> handle(sender, raw));
    }

    public boolean handle(Player sender, String rawMessage) {
        return handle(sender, rawMessage, (java.util.Collection<String>) null);
    }

    /**
     * @param onlyChannel 非空则只发到该频道一次，不改 speak/主频（其他频道设置保持原样）
     */
    public boolean handle(Player sender, String rawMessage, String onlyChannel) {
        return handle(sender, rawMessage,
                onlyChannel == null || onlyChannel.isBlank() ? null : java.util.List.of(onlyChannel));
    }

    /**
     * @param onlyChannels 非空则只发到这些频道（可多选），不改 speak/主频
     */
    public boolean handle(Player sender, String rawMessage, java.util.Collection<String> onlyChannels) {
        if (!Perms.has(sender, "goodchat.use")) {
            sender.sendMessage(Texts.style(Lang.get().raw("msg.no-permission", "没有权限")));
            return false;
        }
        if (plugin.storage().isChatBanned(sender.getUniqueId())) {
            sender.sendMessage(Texts.style(Lang.get().raw("msg.chat-banned", "你已被禁止聊天")));
            return false;
        }
        if (plugin.antiSpam().blocked(sender, rawMessage)) {
            sender.sendMessage(Texts.style(Lang.get().raw("msg.spam", "发送过快或重复过多")));
            return false;
        }
        WordFilter.Result filtered = plugin.wordFilter().check(sender, rawMessage);
        if (filtered.blocked()) {
            sender.sendMessage(Texts.style(Lang.get().raw("msg.filter-blocked", "消息含违禁词，已拦截")));
            return false;
        }
        if (filtered.warned()) {
            sender.sendMessage(Texts.style(Lang.get().raw("msg.filter-warn", "消息含敏感词，已替换")));
        }
        boolean miniMessage = plugin.getConfig().getBoolean("format.chat-minimessage", false)
                && Perms.has(sender, "goodchat.chat.minimessage");
        String body = plugin.emotes().apply(filtered.text(), miniMessage);
        Set<Player> mentioned = new HashSet<>();
        java.util.List<String> mentionNames = MentionService.scan(body);
        body = plugin.mentions().apply(sender, body, mentioned);
        if (plugin.settings().itemShowEnabled() && Perms.has(sender, "goodchat.item")) {
            String token = plugin.settings().itemToken();
            if (token != null && !token.isBlank()) body = body.replace(token, "<show>hand</show>");
        }

        Set<String> targets = new HashSet<>();
        if (onlyChannels != null && !onlyChannels.isEmpty()) {
            for (String ch : onlyChannels) {
                if (ch != null && !ch.isBlank()) {
                    targets.add(ch.toLowerCase(java.util.Locale.ROOT));
                }
            }
        } else {
            targets.addAll(plugin.channels().speaking(sender));
        }
        Set<Player> notified = new HashSet<>();
        boolean any = false;
        Set<String> crossChannels = new HashSet<>();
        for (String channelId : targets) {
            if (plugin.storage().isChannelBanned(sender.getUniqueId(), channelId)) {
                continue;
            }
            Settings.ChannelDef access = plugin.channels().get(channelId);
            if (access == null || !plugin.channels().canAccess(sender, access)) {
                continue;
            }
            any = true;
            Component formatted = plugin.formatEngine().format(sender, channelId, body);
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                // 自己的发言永远能看到，避免历史自屏蔽数据让人以为“发不出去”
                if (viewer.getUniqueId().equals(sender.getUniqueId())
                        && (plugin.runtime() == null || !plugin.runtime().isListenDenied(channelId, viewer.getUniqueId()))) {
                    viewer.sendMessage(formatted);
                    continue;
                }
                if (plugin.channels().canHear(viewer, channelId, sender.getUniqueId())) {
                    viewer.sendMessage(formatted);
                    if (mentioned.contains(viewer) && notified.add(viewer)) {
                        plugin.mentions().notifyLocal(sender, viewer);
                    }
                }
            }
            Bukkit.getConsoleSender().sendMessage(formatted);
            if (plugin.settings().historyEnabled()) {
                plugin.storage().addHistory(channelId, sender.getName(), sender.getUniqueId().toString(), body, System.currentTimeMillis());
            }
            if (access.crossServer() && plugin.bridge() != null) {
                crossChannels.add(channelId);
                plugin.bridge().publishChat(sender, channelId, body, formatted);
            }
            if (plugin.qqBridge() != null) plugin.qqBridge().publishChat(sender, channelId, body);
        }
        // 跨服 @：本服已提醒过本地玩家，对端服务器用自己的配置提醒其在线玩家
        if (!crossChannels.isEmpty() && !mentionNames.isEmpty()
                && plugin.settings().mentionEnabled() && Perms.has(sender, "goodchat.mention")) {
            plugin.bridge().publishMention(sender, String.join(",", mentionNames), rawMessage, crossChannels);
        }
        if (!any) {
            sender.sendMessage(Texts.style(onlyChannels != null && !onlyChannels.isEmpty()
                    ? "<red>无法发到该频道（无权限或已封禁）"
                    : Lang.get().raw("msg.channel-banned", "你已被禁止在该频道发言")));
            return false;
        }
        plugin.levels().onChat(sender);
        return true;
    }

    public void deliverRemote(String channelId, String senderName, java.util.UUID senderUuid,
                              Component formatted, String rawBody) {
        Settings.ChannelDef def = plugin.channels().get(channelId);
        if (def == null || !def.crossServer()) {
            return;
        }
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            if (plugin.channels().canHear(viewer, channelId, senderUuid)) {
                viewer.sendMessage(formatted);
            }
        }
        Bukkit.getConsoleSender().sendMessage(Component.text("[remote:" + senderName + "] ").append(formatted));
        if (plugin.settings().historyEnabled()) {
            String body = rawBody == null ? "" : rawBody;
            plugin.storage().addHistory(channelId, senderName,
                    senderUuid == null ? "" : senderUuid.toString(),
                    body, System.currentTimeMillis());
        }
    }
}
