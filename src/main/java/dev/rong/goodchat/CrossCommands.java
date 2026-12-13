package dev.rong.goodchat;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.util.Locale;
import java.util.Map;

public final class CrossCommands implements Listener {
    private final GoodChatPlugin plugin;

    public CrossCommands(GoodChatPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        String message = event.getMessage();
        if (message == null || !message.startsWith("/")) {
            return;
        }
        String without = message.substring(1).trim();
        int space = without.indexOf(' ');
        String label = (space < 0 ? without : without.substring(0, space)).toLowerCase(Locale.ROOT);
        String args = space < 0 ? "" : without.substring(space + 1).trim();
        Settings.CrossCommandDef def = plugin.settings().crossCommands().get(label);
        if (def == null) {
            return;
        }
        Player player = event.getPlayer();
        if (!Perms.has(player, def.permission())) {
            player.sendMessage(Texts.style(Lang.get().raw("msg.no-permission", "没有权限")));
            event.setCancelled(true);
            return;
        }
        if (plugin.bridge() == null) {
            player.sendMessage(Texts.style(Lang.get().raw("msg.bridge-off", "跨服未启用")));
            event.setCancelled(true);
            return;
        }
        String remote = Texts.applyVars(def.remote(), Map.of(
                "player", player.getName(),
                "uuid", player.getUniqueId().toString(),
                "args", args,
                "server", plugin.settings().serverId()
        ));
        plugin.bridge().publishCmd(player.getName(), remote);
        player.sendMessage(Texts.style(Lang.get().raw("msg.cross-sent", "已发送跨服指令")));
        event.setCancelled(true);
    }
}
