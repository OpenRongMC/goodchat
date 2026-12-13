package dev.rong.goodchat.command;

import dev.rong.goodchat.GoodChatPlugin;
import dev.rong.goodchat.Texts;
import dev.rong.goodchat.ui.TitleShopMenu;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.List;

public final class TitleShopCommand implements CommandExecutor, TabCompleter {
    private final GoodChatPlugin plugin;
    private final TitleShopMenu menu;
    public TitleShopCommand(GoodChatPlugin plugin, TitleShopMenu menu) { this.plugin = plugin; this.menu = menu; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("仅玩家可打开称号商店"); return true; }
        if (!plugin.getConfig().getBoolean("title-shop.enabled", false)) { player.sendMessage(Texts.style("<red>称号商店未开启")); return true; }
        if (!player.hasPermission("goodchat.title.shop")) { player.sendMessage(Texts.style("<red>没有商店权限")); return true; }
        String type = args.length == 0 ? "" : args[0];
        if (!type.isBlank() && plugin.titleShop().types(player).stream().noneMatch(type::equalsIgnoreCase)) {
            player.sendMessage(Texts.style("<red>该类型没有可购买的头衔")); return true;
        }
        menu.open(player, type, 0);
        return true;
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!(sender instanceof Player player) || args.length != 1) return List.of();
        return plugin.titleShop().types(player).stream().filter(type -> type.startsWith(args[0])).toList();
    }
}
