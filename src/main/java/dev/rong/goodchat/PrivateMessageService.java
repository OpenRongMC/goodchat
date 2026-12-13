package dev.rong.goodchat;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class PrivateMessageService {
    private final GoodChatPlugin plugin;
    private final Map<UUID, UUID> lastReply = new ConcurrentHashMap<>();
    /** 跨服私聊的回复对象（玩家名），本服回复表为空时使用。 */
    private final Map<UUID, String> lastRemoteReply = new ConcurrentHashMap<>();

    public PrivateMessageService(GoodChatPlugin plugin) {
        this.plugin = plugin;
    }

    public String send(Player from, Player to, String message) {
        if (!plugin.settings().pmEnabled()) return Lang.get().raw("msg.pm-off", "私聊未启用");
        if (plugin.storage().isChatBanned(from.getUniqueId())) return Lang.get().raw("msg.chat-banned", "你已被禁止聊天");
        if (plugin.mutes().isMuted(to, from.getUniqueId())) return Lang.get().raw("msg.pm-blocked", "对方屏蔽了你");
        WordFilter.Result fr = plugin.wordFilter().check(from, message);
        if (fr.blocked()) return Lang.get().raw("msg.filter-blocked", "消息含违禁词，已拦截");
        String body = plugin.emotes().apply(fr.text());
        Map<String, String> vars = Map.of(
                "from", plugin.nicknames().display(from, "private-message"),
                "to", plugin.nicknames().display(to, "private-message"),
                "message", body,
                "player", from.getName()
        );
        Component c = Texts.style(Texts.applyVars(plugin.settings().pmFormat(), vars));
        from.sendMessage(c);
        to.sendMessage(c);
        lastReply.put(to.getUniqueId(), from.getUniqueId());
        lastReply.put(from.getUniqueId(), to.getUniqueId());
        lastRemoteReply.remove(to.getUniqueId());
        lastRemoteReply.remove(from.getUniqueId());
        spy(from, to, vars);
        return null;
    }

    /**
     * 按名字发私聊：本服在线则走本地；否则（允许时）转发到跨服桥。
     * 返回 null 表示已处理，非 null 为错误提示。
     */
    public String sendToName(Player from, String targetName, String message) {
        Player local = Bukkit.getPlayerExact(targetName);
        if (local != null) {
            return send(from, local, message);
        }
        if (!plugin.settings().pmEnabled()) return Lang.get().raw("msg.pm-off", "私聊未启用");
        if (!plugin.settings().pmCrossServer() || plugin.bridge() == null) {
            return Lang.get().raw("msg.pm-offline", "玩家不在线");
        }
        if (plugin.storage().isChatBanned(from.getUniqueId())) return Lang.get().raw("msg.chat-banned", "你已被禁止聊天");
        WordFilter.Result fr = plugin.wordFilter().check(from, message);
        if (fr.blocked()) return Lang.get().raw("msg.filter-blocked", "消息含违禁词，已拦截");
        String body = plugin.emotes().apply(fr.text());
        Map<String, String> vars = Map.of(
                "from", plugin.nicknames().display(from, "private-message"),
                "to", targetName,
                "message", body,
                "player", from.getName()
        );
        String mini = Texts.applyVars(plugin.settings().pmFormat(), vars);
        plugin.bridge().publishPm(from, targetName, body, mini);
        from.sendMessage(Texts.style(Texts.applyVars(
                Lang.get().raw("msg.pm-cross-sent", "<gray>已跨服私聊 <white>%to%"), Map.of("to", targetName))));
        lastRemoteReply.put(from.getUniqueId(), targetName);
        lastReply.remove(from.getUniqueId());
        return null;
    }

    /** 收到别的服的私聊（BridgeBus 已在主线程调用）。 */
    public void receiveRemote(String senderName, Player to, Component chat, String raw) {
        if (senderName == null || senderName.isBlank()) return;
        if (chat != null) {
            to.sendMessage(chat);
        }
        lastRemoteReply.put(to.getUniqueId(), senderName);
        lastReply.remove(to.getUniqueId());
        FoliaTasks.runEntity(plugin, to, () -> {
            try {
                to.playSound(to.getLocation(), org.bukkit.Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6f, 1.4f);
            } catch (Throwable ignored) {
            }
        });
        Map<String, String> vars = Map.of(
                "from", senderName,
                "to", to.getName(),
                "message", raw == null ? "" : raw,
                "player", senderName
        );
        String spyLine = Texts.applyVars(plugin.settings().pmSpyFormat(), vars);
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (Perms.has(p, "goodchat.pm.spy") && !p.getUniqueId().equals(to.getUniqueId())) {
                p.sendMessage(Texts.style(spyLine));
            }
        }
    }

    private void spy(Player from, Player to, Map<String, String> vars) {
        Component spy = Texts.style(Texts.applyVars(plugin.settings().pmSpyFormat(), vars));
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (Perms.has(p, "goodchat.pm.spy") && !p.equals(from) && !p.equals(to)) {
                p.sendMessage(spy);
            }
        }
    }

    public UUID last(UUID player) {
        return lastReply.get(player);
    }

    public String lastRemote(UUID player) {
        return lastRemoteReply.get(player);
    }
}
