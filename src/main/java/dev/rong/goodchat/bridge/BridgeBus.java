package dev.rong.goodchat.bridge;

import dev.rong.goodchat.GoodChatPlugin;
import dev.rong.goodchat.Texts;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.UUID;

public final class BridgeBus {
    private final GoodChatPlugin plugin;
    private RedisBridge redis;
    private TcpBridge tcp;
    private boolean useRedis;

    public BridgeBus(GoodChatPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        if (!plugin.settings().featureBridge()) {
            plugin.getLogger().info("跨服未启用");
            return;
        }
        ConsumerHandler handler = this::handleIncoming;
        redis = new RedisBridge(plugin);
        useRedis = redis.start(handler);
        if (!useRedis) {
            if (redis != null) {
                redis.stop();
            }
            redis = null;
            tcp = new TcpBridge(plugin);
            tcp.start(handler);
        }
    }

    public void stop() {
        if (redis != null) {
            redis.stop();
            redis = null;
        }
        if (tcp != null) {
            tcp.stop();
            tcp = null;
        }
        useRedis = false;
    }

    /** reload 后按最新配置重建桥。 */
    public void restart() {
        stop();
        start();
    }

    public String statusLine() {
        if (!plugin.settings().featureBridge()) {
            return "disabled";
        }
        if (useRedis) {
            return "Redis";
        }
        if (tcp != null && plugin.settings().peersEnabled()) {
            return "TCP peers";
        }
        return "off";
    }

    public void publishChat(Player player, String channel, String raw, Component formatted) {
        BridgeEvent event = BridgeEvent.chat(
                plugin.settings().serverId(), channel, player.getName(), player.getUniqueId(),
                raw, GsonComponentSerializer.gson().serialize(formatted));
        publish(event);
    }

    public void publishShout(Player player, String megaId, String raw, String miniPayload) {
        BridgeEvent event = BridgeEvent.shout(
                plugin.settings().serverId(), megaId, player.getName(), player.getUniqueId(),
                raw, miniPayload);
        publish(event);
    }

    public void publishCmd(String sender, String remote) {
        publish(BridgeEvent.cmd(plugin.settings().serverId(), sender, remote));
    }

    /** 跨服私聊：目标不在本服时转发。 */
    public void publishPm(Player from, String targetName, String raw, String miniForTarget) {
        publish(BridgeEvent.pm(plugin.settings().serverId(), from.getName(), from.getUniqueId(),
                targetName, raw, miniForTarget));
    }

    /** 跨服 @ 提醒：只带目标名，对端用自己的语言/格式提醒。 */
    public void publishMention(Player from, String targetsCsv, String raw, java.util.Set<String> channels) {
        if (targetsCsv == null || targetsCsv.isBlank()) return;
        BridgeEvent event = BridgeEvent.mention(plugin.settings().serverId(), from.getName(), from.getUniqueId(), targetsCsv, raw);
        event.mentionChannels = channels;
        event.senderDisplay = plugin.nicknames().display(from, "mention");
        publish(event);
    }

    private void publish(BridgeEvent event) {
        String json = BridgeCodec.encode(event);
        if (useRedis && redis != null) {
            dev.rong.goodchat.FoliaTasks.runAsync(plugin, () -> redis.publish(json));
        } else if (tcp != null) {
            dev.rong.goodchat.FoliaTasks.runAsync(plugin, () -> tcp.publish(json));
        }
    }

    private void handleIncoming(String json) {
        try {
            BridgeEvent event = BridgeCodec.decode(json);
            if (event == null || event.serverId == null) {
                return;
            }
            if (event.serverId.equals(plugin.settings().serverId())) {
                return;
            }
            dev.rong.goodchat.FoliaTasks.runGlobal(plugin, () -> apply(event));
        } catch (Exception exception) {
            plugin.getLogger().warning("跨服消息解析失败: " + exception.getMessage());
        }
    }

    private void apply(BridgeEvent event) {
        switch (event.type == null ? "" : event.type) {
            case "CHAT" -> {
                Component component = parseComponent(event.miniMessagePayload);
                UUID uuid;
                try {
                    uuid = UUID.fromString(event.uuid);
                } catch (Exception ex) {
                    uuid = new UUID(0, 0);
                }
                plugin.pipeline().deliverRemote(event.channel, event.sender, uuid, component, event.raw);
            }
            case "SHOUT" -> {
                Component component = event.miniMessagePayload != null && event.miniMessagePayload.startsWith("{")
                        ? parseComponent(event.miniMessagePayload)
                        : Texts.style(event.miniMessagePayload == null ? event.raw : event.miniMessagePayload);
                for (Player online : Bukkit.getOnlinePlayers()) {
                    online.sendMessage(component);
                }
                Bukkit.getConsoleSender().sendMessage(component);
            }
            case "CMD" -> {
                String remote = event.remoteCommand;
                if (remote != null && !remote.isBlank()) {
                    if (!allowedRemoteCommand(remote)) {
                        plugin.getLogger().warning("拒绝跨服指令（不在白名单）: " + remote);
                        return;
                    }
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), remote);
                }
            }
            case "PM" -> {
                if (event.target == null || event.target.isBlank()) return;
                Player to = Bukkit.getPlayerExact(event.target);
                if (to == null) return;
                Component component = parseComponent(event.miniMessagePayload);
                plugin.pms().receiveRemote(event.sender, to, component, event.raw);
            }
            case "MENTION" -> {
                if (event.targets == null || event.targets.isBlank()) return;
                UUID senderId = null;
                try {
                    senderId = UUID.fromString(event.uuid);
                } catch (IllegalArgumentException | NullPointerException ignored) {
                }
                UUID source = senderId;
                for (String name : event.targets.split(",")) {
                    String trimmed = name.trim();
                    if (trimmed.isEmpty()) continue;
                    Player to = Bukkit.getPlayerExact(trimmed);
                    if (to != null && (source == null || !to.getUniqueId().equals(source))
                            && (event.mentionChannels == null || event.mentionChannels.isEmpty()
                            || event.mentionChannels.stream().anyMatch(channel -> plugin.channels().canHear(to, channel, source)))) {
                        plugin.mentions().notifyRemote(event.sender, event.senderDisplay, to);
                    }
                }
            }
            default -> {
            }
        }
    }

    /** 跨服指令白名单：只看第一个词（去掉前导 /）。 */
    private boolean allowedRemoteCommand(String remote) {
        String cmd = remote.trim();
        if (cmd.startsWith("/")) cmd = cmd.substring(1).trim();
        if (cmd.isEmpty()) return false;
        int space = cmd.indexOf(' ');
        String head = (space < 0 ? cmd : cmd.substring(0, space)).toLowerCase(java.util.Locale.ROOT);
        int colon = head.indexOf(':');
        if (colon >= 0) head = head.substring(colon + 1);
        return plugin.settings().crossCommandAllow().contains(head);
    }

    private static Component parseComponent(String payload) {
        if (payload == null || payload.isBlank()) {
            return Component.empty();
        }
        try {
            if (payload.trim().startsWith("{")) {
                return GsonComponentSerializer.gson().deserialize(payload);
            }
        } catch (Exception ignored) {
        }
        return Texts.style(payload);
    }

    @FunctionalInterface
    private interface ConsumerHandler extends java.util.function.Consumer<String> {}
}
