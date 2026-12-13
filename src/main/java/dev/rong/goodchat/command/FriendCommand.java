package dev.rong.goodchat.command;

import dev.rong.goodchat.GoodChatPlugin;
import dev.rong.goodchat.Texts;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Set;
import java.util.UUID;

public final class FriendCommand implements CommandExecutor {
    private final GoodChatPlugin plugin;
    public FriendCommand(GoodChatPlugin plugin) { this.plugin = plugin; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) return true;
        if (args.length == 0 || args[0].equalsIgnoreCase("list")) {
            Set<UUID> friends = plugin.storage().friends(player.getUniqueId());
            Set<UUID> requests = plugin.storage().friendRequests(player.getUniqueId());
            say(player, "好友: " + names(friends) + " · 待处理申请: " + names(requests));
            say(player, "/friend add|accept|deny|remove <玩家>");
            return true;
        }
        if (args.length < 2) { say(player, "用法: /friend add|accept|deny|remove <玩家>"); return true; }
        OfflinePlayer other = Bukkit.getPlayerExact(args[1]);
        if (other == null) other = Bukkit.getOfflinePlayerIfCached(args[1]);
        if (other == null || (!other.hasPlayedBefore() && !other.isOnline())) { say(player, "找不到该玩家"); return true; }
        UUID me = player.getUniqueId(), target = other.getUniqueId();
        if (me.equals(target)) { say(player, "不能添加自己为好友"); return true; }
        try {
            switch (args[0].toLowerCase(java.util.Locale.ROOT)) {
                case "add" -> {
                    if (plugin.storage().friends(me).contains(target)) { say(player, "已经是好友"); return true; }
                    if (plugin.storage().friendRequests(me).contains(target)) {
                        plugin.storage().acceptFriend(me, target);
                        say(player, "已接受 " + other.getName() + " 的申请");
                    } else {
                        plugin.storage().requestFriend(me, target);
                        say(player, "已向 " + other.getName() + " 发送好友申请");
                    }
                    if (other.isOnline() && other.getPlayer() != null && !plugin.storage().friends(me).contains(target))
                        say(other.getPlayer(), player.getName() + " 向你发送了好友申请；使用 /friend accept " + player.getName());
                }
                case "accept" -> {
                    if (!plugin.storage().friendRequests(me).contains(target)) { say(player, "没有这条申请"); return true; }
                    plugin.storage().acceptFriend(me, target);
                    say(player, "已和 " + other.getName() + " 成为好友");
                    if (other.isOnline() && other.getPlayer() != null) say(other.getPlayer(), player.getName() + " 接受了好友申请");
                }
                case "deny" -> {
                    if (!plugin.storage().friendRequests(me).contains(target)) { say(player, "没有这条申请"); return true; }
                    plugin.storage().removeFriend(me, target);
                    say(player, "已拒绝申请");
                }
                case "remove" -> { plugin.storage().removeFriend(me, target); say(player, "已删除好友或取消申请"); }
                default -> say(player, "用法: /friend add|accept|deny|remove <玩家>");
            }
        } catch (Exception ex) { say(player, "好友操作失败: " + ex.getMessage()); }
        return true;
    }

    private String names(Set<UUID> ids) {
        if (ids.isEmpty()) return "无";
        return ids.stream().map(Bukkit::getOfflinePlayer).map(p -> p.getName() == null ? p.getUniqueId().toString() : p.getName())
                .sorted().collect(java.util.stream.Collectors.joining(", "));
    }
    private void say(Player player, String message) { player.sendMessage(Texts.style("<aqua>[好友] <white>" + message)); }
}
