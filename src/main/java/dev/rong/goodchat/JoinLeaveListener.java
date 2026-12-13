package dev.rong.goodchat;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class JoinLeaveListener implements Listener {
    private final GoodChatPlugin plugin;

    public JoinLeaveListener(GoodChatPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        int unread = plugin.storage().unreadMail(player.getUniqueId());
        if (unread > 0) player.sendMessage(Texts.style("<aqua>[消息盒子] <white>你有 " + unread
                + " 条未读消息，使用 <yellow>/mail inbox <white>查看"));
        int requests = plugin.storage().friendRequests(player.getUniqueId()).size();
        if (requests > 0) player.sendMessage(Texts.style("<aqua>[好友] <white>你有 " + requests
                + " 条待处理申请，使用 <yellow>/friend list <white>查看"));
        // 自己不看 [+] 自己：取消原版 joinMessage，再发给其他人
        if (plugin.settings().joinLeaveEnabled()) {
            String fmt = plugin.settings().joinFormat();
            for (String titleId : plugin.storage().getEquippedTitles(player.getUniqueId())) {
                String special = plugin.getConfig().getString("join-leave.title-join." + titleId, "");
                if (!special.isBlank() && plugin.titles().resolveDef(player, titleId) != null) {
                    fmt = special;
                    break;
                }
            }
            if (fmt != null && !fmt.isBlank()) {
                event.joinMessage(null);
                String nick = plugin.nicknames().display(player, "join-leave");
                Component msg = Texts.style(Texts.applyPapi(player, Texts.applyVars(fmt, vars(player, nick))));
                for (Player viewer : Bukkit.getOnlinePlayers()) {
                    if (!viewer.getUniqueId().equals(player.getUniqueId())) {
                        viewer.sendMessage(msg);
                    }
                }
                Bukkit.getConsoleSender().sendMessage(msg);
            }
        }
        if (plugin.titleRules() != null) {
            FoliaTasks.runEntityDelayed(plugin, player, () -> {
                if (player.isOnline()) plugin.titleRules().onJoin(player);
            }, 5L);
        }
        if (!plugin.settings().welcomeEnabled()) {
            return;
        }
        List<String> lines = plugin.runtime() == null
                ? plugin.settings().welcomeLines()
                : plugin.runtime().effectiveWelcomeLines();
        if (lines == null || lines.isEmpty()) {
            return;
        }
        int delay = Math.max(1, plugin.settings().welcomeDelayTicks());
        FoliaTasks.runEntityDelayed(plugin, player, () -> {
            if (!player.isOnline()) {
                return;
            }
            String nick = plugin.nicknames().display(player, "welcome");
            Map<String, String> map = vars(player, nick);
            for (String line : lines) {
                if (line == null || line.isBlank()) {
                    continue;
                }
                player.sendMessage(Texts.style(Texts.applyPapi(player, Texts.applyVars(line, map))));
            }
        }, delay);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        plugin.channels().onQuit(player.getUniqueId());
        if (!plugin.settings().joinLeaveEnabled()) {
            return;
        }
        String fmt = plugin.settings().quitFormat();
        if (fmt == null || fmt.isBlank()) {
            return;
        }
        String nick = plugin.nicknames().display(player, "join-leave");
        event.quitMessage(Texts.style(Texts.applyPapi(player, Texts.applyVars(fmt, vars(player, nick)))));
    }

    private Map<String, String> vars(Player player, String nick) {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("player", player.getName());
        map.put("nickname", nick);
        map.put("uuid", player.getUniqueId().toString());
        map.put("server", plugin.settings().serverId());
        map.put("channel", plugin.channels().active(player));
        map.put("title", plugin.titles().resolve(player).display());
        return map;
    }
}
