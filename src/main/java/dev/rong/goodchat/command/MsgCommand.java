package dev.rong.goodchat.command;

import dev.rong.goodchat.GoodChatPlugin;
import dev.rong.goodchat.Texts;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class MsgCommand implements CommandExecutor, TabCompleter {
    private final GoodChatPlugin plugin;

    public MsgCommand(GoodChatPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("仅玩家");
            return true;
        }
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (name.equals("r") || name.equals("reply")) {
            if (args.length < 1) {
                player.sendMessage(Texts.style("<gray>用法: /r <消息>"));
                return true;
            }
            String msg = String.join(" ", args);
            UUID last = plugin.pms().last(player.getUniqueId());
            if (last != null) {
                Player to = Bukkit.getPlayer(last);
                if (to != null) {
                    String err = plugin.pms().send(player, to, msg);
                    if (err != null) player.sendMessage(Texts.style("<red>" + err));
                    return true;
                }
            }
            String remote = plugin.pms().lastRemote(player.getUniqueId());
            if (remote == null || remote.isBlank()) {
                player.sendMessage(Texts.style("<gray>没有可回复对象"));
                return true;
            }
            String err = plugin.pms().sendToName(player, remote, msg);
            if (err != null) player.sendMessage(Texts.style("<red>" + err));
            return true;
        }
        if (args.length < 2) {
            player.sendMessage(Texts.style("<gray>用法: /msg <玩家> <消息>"));
            return true;
        }
        String err = plugin.pms().sendToName(player, args[0],
                String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
        if (err != null) player.sendMessage(Texts.style("<red>" + err));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1 && command.getName().equalsIgnoreCase("msg")) {
            List<String> names = new ArrayList<>();
            String p = args[0].toLowerCase(Locale.ROOT);
            for (Player pl : Bukkit.getOnlinePlayers()) {
                if (pl.getName().toLowerCase(Locale.ROOT).startsWith(p)) names.add(pl.getName());
            }
            return names;
        }
        return List.of();
    }
}
