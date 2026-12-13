package dev.rong.goodchat.storage;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public interface Storage {
    void open() throws Exception;

    void close();

    String getActiveChannel(UUID player);

    void setActiveChannel(UUID player, String channel);

    Set<String> getListening(UUID player);

    void setListening(UUID player, Set<String> channels);

    Set<String> getSpeaking(UUID player);

    void setSpeaking(UUID player, Set<String> channels);

    boolean isMuted(UUID viewer, UUID target);

    void setMuted(UUID viewer, UUID target, boolean muted);

    Set<UUID> listMuted(UUID viewer);

    /** 好友关系；pending 的 owner 是申请人，target 是接收人。 */
    void requestFriend(UUID owner, UUID target);
    void acceptFriend(UUID owner, UUID target);
    void removeFriend(UUID owner, UUID target);
    Set<UUID> friends(UUID owner);
    Set<UUID> friendRequests(UUID target);

    long addMail(UUID target, String sender, String message);
    List<MailRow> mail(UUID target, int limit);
    int unreadMail(UUID target);
    void readMail(UUID target, long id);

    record MailRow(long id, long time, String sender, String message, boolean read) {}

    /** 兼容：返回第一个已装备头衔，无则 null */
    String getEquippedTitle(UUID player);

    void setEquippedTitle(UUID player, String titleId);

    /** 已装备头衔（有序，前→后） */
    List<String> getEquippedTitles(UUID player);

    void setEquippedTitles(UUID player, List<String> titleIds);

    Set<String> ownedTitles(UUID player);

    void grantTitle(UUID player, String titleId);

    /** Grant a title until epoch milliseconds; zero means permanent. */
    void grantTimedTitle(UUID player, String titleId, long expiresAt);

    Map<String, Long> timedTitles(UUID player);

    void revokeTitle(UUID player, String titleId);

    Map<String, TitleRow> listTitles();

    void upsertTitle(TitleRow row);

    void deleteTitle(String id);

    /** Plugin currency balance by UUID. */
    long titleCoins(UUID player);

    /** Atomically add (positive) or spend (negative); rejects negative balances and overflow. */
    boolean changeTitleCoins(UUID player, long delta);

    List<String> extraFilterWords();

    void addFilterWord(String word);

    void removeFilterWord(String word);

    long getShoutCooldown(UUID player, String megaphoneId);

    void setShoutCooldown(UUID player, String megaphoneId, long untilMs);

    boolean isComplexMode(UUID player);

    void setComplexMode(UUID player, boolean complex);

    boolean isUiChest(UUID player);

    void setUiChest(UUID player, boolean chest);

    Map<String, ChannelRow> listCustomChannels();

    void upsertChannel(ChannelRow row);

    void deleteChannel(String id);

    void addHistory(String channel, String sender, String uuid, String message, long time);

    List<HistoryRow> history(String channel, int limit);

    /** 举报落库（持久记录，供 /gchat report list 查看） */
    void addReport(ReportRow row);

    List<ReportRow> reports(int limit);

    int countReports();

    String getNickname(UUID player);

    void setNickname(UUID player, String nick);

    int getChatCount(UUID player);

    int addChatCount(UUID player, int delta);

    boolean isChatBanned(UUID player);

    void setChatBanned(UUID player, boolean banned);

    boolean isChannelBanned(UUID player, String channel);

    void setChannelBanned(UUID player, String channel, boolean banned);

    boolean hasChannelAccess(UUID player, String channel);

    void grantChannelAccess(UUID player, String channel);

    void revokeChannelAccess(UUID player, String channel);

    String getChannelOwner(String channel);

    void setChannelOwner(String channel, UUID owner);

    Set<UUID> getChannelAdmins(String channel);

    void setChannelAdmin(String channel, UUID player, boolean admin);

    record TitleRow(String id, String display, String hover, String permission) {}

    record ChannelRow(String id, String display, String permission, boolean listenDefault, boolean crossServer,
                      boolean isPrivate, String password, String ownerUuid) {}

    record HistoryRow(String channel, String sender, String uuid, String message, long time) {}

    record ReportRow(long id, long time, String server, String reporter, String reporterUuid,
                     String target, String targetUuid, String reason) {}
}
