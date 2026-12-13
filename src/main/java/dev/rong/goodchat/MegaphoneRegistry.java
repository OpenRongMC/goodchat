package dev.rong.goodchat;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public final class MegaphoneRegistry {
    private final GoodChatPlugin plugin;

    public MegaphoneRegistry(GoodChatPlugin plugin) {
        this.plugin = plugin;
    }

    public Map<String, Settings.MegaphoneDef> all() {
        return plugin.settings().megaphones();
    }

    public String shout(Player player, String megaId, String message) {
        return shout(player, megaId, message, ScreenDisplay.Mode.CHAT);
    }

    public String shout(Player player, String megaId, String message, ScreenDisplay.Mode display) {
        if (!plugin.settings().featureMegaphones()) {
            return Lang.get().raw("msg.shout-disabled", "大喇叭未启用");
        }
        Settings.MegaphoneDef def = plugin.settings().megaphones().get(megaId.toLowerCase(Locale.ROOT));
        if (def == null) return Lang.get().raw("msg.shout-unknown", "未知大喇叭类型");
        if (!Perms.has(player, def.permission())) return Lang.get().raw("msg.no-permission", "没有权限");
        long until = plugin.storage().getShoutCooldown(player.getUniqueId(), def.id());
        long now = System.currentTimeMillis();
        if (until > now) {
            return Lang.get().get("msg.shout-cooldown", "冷却中，剩余 {0}s", (until - now) / 1000);
        }
        WordFilter.Result filtered = plugin.wordFilter().check(player, message);
        if (filtered.blocked()) return Lang.get().raw("msg.filter-blocked", "消息含违禁词，已拦截");
        if (def.cost() > 0 && !plugin.economy().take(player, def.cost())) {
            return Lang.get().get("msg.shout-nomoney", "余额不足（需要 {0}）", def.cost());
        }
        String body = plugin.emotes().apply(filtered.text());
        java.util.Set<Player> mentioned = new java.util.HashSet<>();
        String text = plugin.mentions().apply(player, body, mentioned);
        String displayName = plugin.nicknames().display(player, "shout");
        ScreenDisplay.Mode mode = display == null ? ScreenDisplay.Mode.CHAT : display;
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("player", displayName);
        vars.put("nickname", displayName);
        vars.put("original_name", player.getName());
        vars.put("message", text);
        vars.put("server", plugin.settings().serverId());
        TitleService.Resolved title = plugin.titles().resolve(player);
        vars.put("title", title.display() == null ? "" : title.display());
        String raw = Texts.applyPapi(player, Texts.applyVars(def.format(), vars));
        Component component = Texts.style(raw);
        Component titleMain = Texts.style(text);
        Component titleSub = Texts.style("<gray>" + displayName);
        for (Player online : Bukkit.getOnlinePlayers()) {
            ScreenDisplay.send(online, mode, component, titleMain, titleSub, component);
            if (mentioned.contains(online)) plugin.mentions().notifyLocal(player, online);
        }
        if (mode.chat()) {
            Bukkit.getConsoleSender().sendMessage(component);
        }
        plugin.storage().setShoutCooldown(player.getUniqueId(), def.id(), now + def.cooldown() * 1000L);
        if (def.crossServer() && plugin.bridge() != null) {
            // 跨服仍发完整聊天格式；对端按聊天展示
            plugin.bridge().publishShout(player, def.id(), text, raw);
            if (plugin.settings().mentionEnabled() && Perms.has(player, "goodchat.mention")) {
                plugin.bridge().publishMention(player, String.join(",", MentionService.scan(body)), body, java.util.Set.of());
            }
        }
        return Lang.get().raw("msg.shout-ok", "已发送大喇叭") + " · " + mode.label();
    }
}
