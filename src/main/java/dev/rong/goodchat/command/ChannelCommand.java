package dev.rong.goodchat.command;

import dev.rong.goodchat.GoodChatPlugin;
import dev.rong.goodchat.Lang;
import dev.rong.goodchat.Texts;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ChannelCommand implements CommandExecutor, TabCompleter {
    private final GoodChatPlugin plugin;

    public ChannelCommand(GoodChatPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("仅玩家");
            return true;
        }
        if (args.length == 0) {
            player.sendMessage(Texts.style(Lang.get().get("msg.channel-now",
                    "主频道 {0}；发言 {1}；收听 {2}",
                    plugin.channels().active(player),
                    String.join(",", plugin.channels().speaking(player)),
                    String.join(",", plugin.channels().listening(player)))));
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("listen")) {
            if (args.length < 3) {
                player.sendMessage(Texts.style("<gray>用法: <white>/channel listen <频道> <on|off>"));
                return true;
            }
            boolean on = args[2].equalsIgnoreCase("on") || args[2].equals("开");
            try {
                plugin.channels().setListen(player, args[1], on);
                player.sendMessage(Texts.style(Lang.get().get("msg.listen-set", "收听 {0}: {1}", args[1], on ? "开" : "关")));
            } catch (Exception ex) {
                player.sendMessage(Texts.style("<red>" + ex.getMessage()));
            }
            return true;
        }
        if (sub.equals("speak") || sub.equals("发")) {
            if (args.length < 3) {
                player.sendMessage(Texts.style("<gray>用法: <white>/channel speak <频道> <on|off>"));
                return true;
            }
            boolean on = args[2].equalsIgnoreCase("on") || args[2].equals("开");
            try {
                plugin.channels().setSpeak(player, args[1], on);
                player.sendMessage(Texts.style(Lang.get().get("msg.speak-set", "发言 {0}: {1}", args[1], on ? "开" : "关")));
            } catch (Exception ex) {
                player.sendMessage(Texts.style("<red>" + ex.getMessage()));
            }
            return true;
        }
        if (sub.equals("join")) {
            if (args.length < 2) {
                player.sendMessage(Texts.style("<gray>用法: <white>/channel join <频道> [密码]"));
                return true;
            }
            try {
                plugin.channels().joinWithPassword(player, args[1], args.length >= 3 ? args[2] : "");
                player.sendMessage(Texts.style(Lang.get().get("msg.channel-set", "主频道: {0}", args[1])));
            } catch (Exception ex) {
                player.sendMessage(Texts.style("<red>" + ex.getMessage()));
            }
            return true;
        }
        // /channel send <id> <消息> — 只发一条到该频道，不改 speak（不关 global）
        if (sub.equals("send") || sub.equals("say") || sub.equals("发一条")) {
            if (args.length < 3) {
                player.sendMessage(Texts.style("<gray>用法: <white>/channel send <频道> <消息>"));
                return true;
            }
            String ch = args[1];
            String msg = String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length));
            if (plugin.pipeline().handle(player, msg, ch)) {
                player.sendMessage(Texts.style("<gray>已发到 <yellow>" + ch + " <dark_gray>（未改发言开关）"));
            }
            return true;
        }
        try {
            plugin.channels().setActive(player, args[0]);
            player.sendMessage(Texts.style(Lang.get().get("msg.channel-set", "主频道: {0}", args[0])));
        } catch (Exception ex) {
            player.sendMessage(Texts.style("<red>" + ex.getMessage()));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> out = new ArrayList<>(plugin.channels().all().keySet());
            out.add("listen");
            out.add("speak");
            out.add("join");
            out.add("send");
            out.add("say");
            String p = args[0].toLowerCase(Locale.ROOT);
            out.removeIf(s -> !s.startsWith(p));
            return out;
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("listen") || args[0].equalsIgnoreCase("speak")
                || args[0].equalsIgnoreCase("发") || args[0].equalsIgnoreCase("join")
                || args[0].equalsIgnoreCase("send") || args[0].equalsIgnoreCase("say")
                || args[0].equalsIgnoreCase("发一条"))) {
            String p = args[1].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>(plugin.channels().all().keySet());
            out.removeIf(s -> !s.startsWith(p));
            return out;
        }
        if (args.length == 3 && (args[0].equalsIgnoreCase("listen") || args[0].equalsIgnoreCase("speak")
                || args[0].equalsIgnoreCase("发"))) {
            return List.of("on", "off");
        }
        return List.of();
    }
}
