package dev.rong.goodchat.command;

import dev.rong.goodchat.GoodChatPlugin;
import dev.rong.goodchat.Texts;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Administrator-controlled title currency; balances are stored by UUID. */
public final class TitleCoinCommand implements CommandExecutor, TabCompleter {
    private final GoodChatPlugin plugin;

    public TitleCoinCommand(GoodChatPlugin plugin) { this.plugin = plugin; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("balance")) {
            UUID target;
            String name;
            if (args.length >= 2) {
                if (!sender.hasPermission("goodchat.title.coin.admin")) { tell(sender, "没有权限查看他人称号币"); return true; }
                target = find(args[1]); name = args[1];
            } else if (sender instanceof Player player) {
                target = player.getUniqueId(); name = player.getName();
            } else { tell(sender, "用法: /titlecoin balance <玩家或UUID>"); return true; }
            if (target == null) { tell(sender, "找不到玩家，请使用 UUID"); return true; }
            try { tell(sender, name + " 的称号币: " + plugin.storage().titleCoins(target)); }
            catch (IllegalStateException ex) { tell(sender, ex.getMessage()); }
            return true;
        }
        if (!sender.hasPermission("goodchat.title.coin.admin")) { tell(sender, "没有称号币管理权限"); return true; }
        if (args.length != 3 || !(args[0].equalsIgnoreCase("give") || args[0].equalsIgnoreCase("take") || args[0].equalsIgnoreCase("set"))) {
            tell(sender, "用法: /titlecoin give|take|set <玩家或UUID> <非负整数>"); return true;
        }
        UUID target = find(args[1]);
        if (target == null) { tell(sender, "找不到玩家，请使用 UUID"); return true; }
        long amount;
        try { amount = Long.parseLong(args[2]); }
        catch (NumberFormatException ex) { tell(sender, "数量必须是非负整数"); return true; }
        if (amount < 0) { tell(sender, "数量必须是非负整数"); return true; }
        try {
            long current = plugin.storage().titleCoins(target);
            long delta = switch (args[0].toLowerCase(Locale.ROOT)) {
                case "give" -> amount;
                case "take" -> -amount;
                default -> amount - current;
            };
            if (!plugin.storage().changeTitleCoins(target, delta)) { tell(sender, "修改失败：余额不足或超出上限"); return true; }
            long balance = plugin.storage().titleCoins(target);
            plugin.getLogger().info("称号币管理: " + sender.getName() + " " + args[0] + " " + target + " " + amount + " -> " + balance);
            tell(sender, args[1] + " 的称号币现为 " + balance);
        } catch (IllegalStateException ex) { tell(sender, ex.getMessage()); }
        return true;
    }

    private static UUID find(String raw) {
        try { return UUID.fromString(raw); } catch (IllegalArgumentException ignored) {}
        Player online = Bukkit.getPlayerExact(raw);
        if (online != null) return online.getUniqueId();
        OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(raw);
        return cached == null ? null : cached.getUniqueId();
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return sender.hasPermission("goodchat.title.coin.admin")
                ? List.of("balance", "give", "take", "set") : List.of("balance");
        if (args.length == 2 && sender.hasPermission("goodchat.title.coin.admin"))
            return Bukkit.getOnlinePlayers().stream().map(Player::getName).filter(name -> name.toLowerCase(Locale.ROOT)
                    .startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
        return List.of();
    }

    private static void tell(CommandSender sender, String text) { sender.sendMessage(Texts.style("<gold>[称号币] <white>" + text)); }
}
