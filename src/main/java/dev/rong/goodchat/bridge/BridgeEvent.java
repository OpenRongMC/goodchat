package dev.rong.goodchat.bridge;

import java.util.UUID;

public final class BridgeEvent {
    public String type; // CHAT | SHOUT | MENTION | CMD | PM
    public String serverId;
    public String channel;
    public String sender;
    public String senderDisplay;
    public String uuid;
    public String megaId;
    public String raw;
    public String miniMessagePayload;
    public String remoteCommand;
    /** 私聊目标名 / @ 提醒目标名（逗号分隔） */
    public String target;
    public String targets;
    public java.util.Set<String> mentionChannels;

    public static BridgeEvent chat(String serverId, String channel, String sender, UUID uuid, String raw, String mini) {
        BridgeEvent e = new BridgeEvent();
        e.type = "CHAT";
        e.serverId = serverId;
        e.channel = channel;
        e.sender = sender;
        e.uuid = uuid.toString();
        e.raw = raw;
        e.miniMessagePayload = mini;
        return e;
    }

    public static BridgeEvent shout(String serverId, String megaId, String sender, UUID uuid, String raw, String mini) {
        BridgeEvent e = new BridgeEvent();
        e.type = "SHOUT";
        e.serverId = serverId;
        e.megaId = megaId;
        e.sender = sender;
        e.uuid = uuid.toString();
        e.raw = raw;
        e.miniMessagePayload = mini;
        return e;
    }

    public static BridgeEvent cmd(String serverId, String sender, String remote) {
        BridgeEvent e = new BridgeEvent();
        e.type = "CMD";
        e.serverId = serverId;
        e.sender = sender;
        e.remoteCommand = remote;
        return e;
    }

    /** 跨服私聊：target = 目标玩家名。 */
    public static BridgeEvent pm(String serverId, String sender, UUID uuid, String target, String raw, String mini) {
        BridgeEvent e = new BridgeEvent();
        e.type = "PM";
        e.serverId = serverId;
        e.sender = sender;
        e.uuid = uuid.toString();
        e.target = target;
        e.raw = raw;
        e.miniMessagePayload = mini;
        return e;
    }

    /** 跨服 @ 提醒：targets = 被 @ 的玩家名，逗号分隔。 */
    public static BridgeEvent mention(String serverId, String sender, UUID uuid, String targets, String raw) {
        BridgeEvent e = new BridgeEvent();
        e.type = "MENTION";
        e.serverId = serverId;
        e.sender = sender;
        e.uuid = uuid.toString();
        e.targets = targets;
        e.raw = raw;
        return e;
    }
}
