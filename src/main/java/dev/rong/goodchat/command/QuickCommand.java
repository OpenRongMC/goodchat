package dev.rong.goodchat.command;

import dev.rong.goodchat.GoodChatPlugin;
import dev.rong.goodchat.Perms;
import dev.rong.goodchat.Texts;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Configured phrases sent through the same entry points as normal messages. */
public final class QuickCommand implements CommandExecutor, TabCompleter {
    private final GoodChatPlugin plugin;

    public QuickCommand(GoodChatPlugin plugin) { this.plugin = plugin; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("仅玩家可使用快捷发送"); return true; }
        if (!plugin.getConfig().getBoolean("quick-send.enabled", true)) { say(player, "快捷发送已关闭"); return true; }
        ConfigurationSection entries = plugin.getConfig().getConfigurationSection("quick-send.phrases");
        if (args.length == 0) {
            if (entries == null || entries.getKeys(false).isEmpty()) { say(player, "没有可用的快捷短语"); return true; }
            say(player, "快捷短语: " + String.join("、", visible(player, entries)));
            say(player, "用法: /gquick <短语ID> [目标玩家]");
            return true;
        }
        String id = args[0].toLowerCase(Locale.ROOT);
        ConfigurationSection entry = entries == null ? null : entries.getConfigurationSection(id);
        if (entry == null) { say(player, "找不到快捷短语: " + id); return true; }
        String permission = entry.getString("permission", "");
        if (permission != null && !permission.isBlank() && !Perms.has(player, permission)) {
            say(player, "没有权限使用该短语"); return true;
        }
        String text = entry.getString("text", "");
        if (text == null || text.isBlank() || text.length() > 1000 || text.contains("\n") || text.contains("\r")) {
            say(player, "短语内容无效"); return true;
        }
        String route = entry.getString("route", "chat").toLowerCase(Locale.ROOT);
        String destination = entry.getString("destination", "").trim();
        if (route.equals("chat")) { plugin.pipeline().handle(player, text); return true; }
        if (route.equals("channel")) {
            if (destination.isEmpty()) { say(player, "该短语未设置频道"); return true; }
            plugin.pipeline().handle(player, text, destination); return true;
        }
        // Normal chat routes already check spam in ChatPipeline. Other routes pass through their
        // existing command/service permission and moderation checks; limit repeated quick sends here.
        if (plugin.antiSpam().blocked(player, text)) { say(player, "发送过快或重复过多"); return true; }
        if (route.equals("pm")) {
            if (args.length < 2) { say(player, "用法: /gquick " + id + " <目标玩家>"); return true; }
            String error = plugin.pms().sendToName(player, args[1], text);
            if (error != null) say(player, error);
            return true;
        }
        if (route.equals("shout")) {
            if (destination.isEmpty()) { say(player, "该短语未设置大喇叭类型"); return true; }
            say(player, plugin.megaphones().shout(player, destination, text));
            return true;
        }
        if (route.equals("broadcast")) {
            if (!Perms.has(player, "goodchat.broadcast")) { say(player, "没有广播权限"); return true; }
            Bukkit.dispatchCommand(player, "gchat broadcast " + (destination.isEmpty() ? "" : destination + " ") + text);
            return true;
        }
        if (route.equals("mail")) {
            if (!player.isOp()) { say(player, "只有 OP 可发送消息盒子内容"); return true; }
            if (args.length < 2) { say(player, "用法: /gquick " + id + " <目标玩家>"); return true; }
            Bukkit.dispatchCommand(player, "mail send " + args[1] + " " + text);
            return true;
        }
        say(player, "未知快捷发送位置: " + route);
        return true;
    }

    private List<String> visible(Player player, ConfigurationSection entries) {
        List<String> ids = new ArrayList<>();
        for (String id : entries.getKeys(false)) {
            String permission = entries.getString(id + ".permission", "");
            if (permission == null || permission.isBlank() || Perms.has(player, permission)) ids.add(id);
        }
        return ids;
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!(sender instanceof Player player) || args.length != 1) return List.of();
        ConfigurationSection entries = plugin.getConfig().getConfigurationSection("quick-send.phrases");
        if (entries == null) return List.of();
        String prefix = args[0].toLowerCase(Locale.ROOT);
        return visible(player, entries).stream().filter(id -> id.startsWith(prefix)).toList();
    }

    private static void say(Player player, String message) { player.sendMessage(Texts.style("<aqua>[快捷发送] <white>" + message)); }
}
