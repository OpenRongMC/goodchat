package dev.rong.goodchat.command;

import dev.rong.goodchat.GoodChatPlugin;
import dev.rong.goodchat.Texts;
import dev.rong.goodchat.storage.Storage;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Arrays;

public final class MailCommand implements CommandExecutor {
    private final GoodChatPlugin plugin;
    public MailCommand(GoodChatPlugin plugin) { this.plugin = plugin; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String action = args.length == 0 ? "inbox" : args[0].toLowerCase(java.util.Locale.ROOT);
        if (action.equals("send")) {
            if (sender instanceof Player player && !player.isOp() && !dev.rong.goodchat.Perms.has(player, "goodchat.mail.staff")) {
                say(sender, "只有 OP、管理员和控制台可以发送消息盒子内容");
                return true;
            }
            if (args.length < 3) { say(sender, "用法: /mail send <玩家> <消息>"); return true; }
            OfflinePlayer target = Bukkit.getPlayerExact(args[1]);
            if (target == null) target = Bukkit.getOfflinePlayerIfCached(args[1]);
            if (target == null || (!target.hasPlayedBefore() && !target.isOnline())) { say(sender, "找不到该玩家"); return true; }
            String body = String.join(" ", Arrays.copyOfRange(args, 2, args.length)).trim();
            if (body.isEmpty() || body.length() > 1000) { say(sender, "消息长度需为 1–1000 字符"); return true; }
            try {
                long id = plugin.storage().addMail(target.getUniqueId(), sender.getName(), body);
                say(sender, "消息已投递给 " + target.getName());
                if (target.isOnline() && target.getPlayer() != null) notify(target.getPlayer(), id, sender.getName(), body);
            } catch (Exception e) { say(sender, "投递失败: " + e.getMessage()); }
            return true;
        }
        if (!(sender instanceof Player player)) { say(sender, "控制台用法: /mail send <玩家> <消息>"); return true; }
        if (action.equals("read")) {
            if (args.length < 2) { say(sender, "用法: /mail read <编号>"); return true; }
            try {
                long id = Long.parseLong(args[1]);
                Storage.MailRow row = plugin.storage().mail(player.getUniqueId(), 100).stream()
                        .filter(m -> m.id() == id).findFirst().orElse(null);
                if (row == null) { say(sender, "找不到这条消息"); return true; }
                player.sendMessage(Texts.style("<aqua>[消息盒子] <white>#" + id + " 来自 " + row.sender() + ": ")
                        .append(Component.text(row.message())));
                plugin.storage().readMail(player.getUniqueId(), id);
            } catch (NumberFormatException e) { say(sender, "消息编号应为数字"); }
            return true;
        }
        if (!action.equals("inbox")) { say(sender, "用法: /mail inbox|read <编号>|send <玩家> <消息>"); return true; }
        say(sender, "消息盒子 · 未读 " + plugin.storage().unreadMail(player.getUniqueId()) + " 条");
        for (Storage.MailRow row : plugin.storage().mail(player.getUniqueId(), 10)) notify(player, row.id(), row.sender(), row.message());
        return true;
    }

    public static void notify(Player player, long id, String sender, String body) {
        int max = Math.max(10, GoodChatPlugin.get().getConfig().getInt("mail.preview-chars", 60));
        String preview = body.length() > max ? body.substring(0, max) + "..." : body;
        Component line = Texts.style("<aqua>[消息盒子] <white>#" + id + " " + sender + ": ")
                .append(Component.text(preview));
        if (body.length() > max) line = line.append(Texts.style(" <yellow>[展开]")
                .clickEvent(ClickEvent.runCommand("/mail read " + id)));
        player.sendMessage(line);
    }

    private void say(CommandSender sender, String msg) { sender.sendMessage(Texts.style("<aqua>[消息盒子] <white>" + msg)); }
}
