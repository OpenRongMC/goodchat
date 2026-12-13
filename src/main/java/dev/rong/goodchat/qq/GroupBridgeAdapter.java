package dev.rong.goodchat.qq;

/** External Bukkit plugins may register another group transport with QqBridge.registerAdapter. */
public interface GroupBridgeAdapter {
    String id();
    void start(Context context) throws Exception;
    void stop();
    /** Return false when this transport cannot send to the group. */
    boolean send(String groupId, String message);

    interface Context {
        void connected();
        void failed(String reason);
        /** mappingId must refer to a configured and verified mapping. */
        void incoming(String mappingId, String sender, String message);
    }
}
