package dev.rong.goodchat;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class Perms {
    private Perms() {
    }

    public static boolean has(CommandSender sender, String node) {
        if (sender == null || node == null || node.isBlank()) {
            return true;
        }
        return sender.hasPermission(node) || sender.hasPermission("goodchat.admin");
    }

    public static boolean canComplex(Player player) {
        return has(player, "goodchat.mode.complex");
    }

    public static boolean bypassFilter(CommandSender sender) {
        return has(sender, "goodchat.bypass.filter");
    }
}
