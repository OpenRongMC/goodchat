package dev.rong.goodchat;

import dev.rong.goodchat.storage.Storage;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.Statistic;
import org.bukkit.configuration.ConfigurationSection;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

public final class ChannelService {
    private static final String EMPTY_SELECTION = "!";
    private final GoodChatPlugin plugin;
    private final Map<UUID, Long> spyUntil = new ConcurrentHashMap<>();
    private final Map<UUID, String> pendingSpy = new ConcurrentHashMap<>();
    private final Map<UUID, String> pendingChannelBan = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> pendingChatBan = new ConcurrentHashMap<>();
    private volatile Map<String, Storage.ChannelRow> customCache;

    public ChannelService(GoodChatPlugin plugin) {
        this.plugin = plugin;
    }

    public void invalidateCache() {
        this.customCache = null;
    }

    public void onQuit(UUID playerId) {
        if (playerId == null) return;
        pendingSpy.remove(playerId);
        pendingChannelBan.remove(playerId);
        pendingChatBan.remove(playerId);
    }

    private Map<String, Storage.ChannelRow> customChannels() {
        Map<String, Storage.ChannelRow> cached = customCache;
        if (cached != null) return cached;
        Map<String, Storage.ChannelRow> fresh = new LinkedHashMap<>(plugin.storage().listCustomChannels());
        customCache = fresh;
        return fresh;
    }

    public Map<String, Settings.ChannelDef> all() {
        Map<String, Settings.ChannelDef> out = new LinkedHashMap<>();
        for (Map.Entry<String, Settings.ChannelDef> e : plugin.settings().channels().entrySet()) {
            if (!plugin.settings().isForcedChannel(e.getKey()) && plugin.runtime() != null && plugin.runtime().isChannelDisabled(e.getKey())) {
                continue;
            }
            out.put(e.getKey(), e.getValue());
        }
        for (Storage.ChannelRow row : customChannels().values()) {
            if (plugin.runtime() != null && plugin.runtime().isChannelDisabled(row.id())) {
                continue;
            }
            if (out.containsKey(row.id())) continue;
            out.put(row.id(), new Settings.ChannelDef(
                    row.id(), row.display(),
                    row.permission() == null || row.permission().isBlank() ? "goodchat.channel." + row.id() : row.permission(),
                    row.listenDefault(), row.crossServer(), "",
                    row.isPrivate(), row.password() == null ? "" : row.password()));
        }
        return out;
    }

    public Settings.ChannelDef get(String id) {
        if (id == null || id.isBlank()) return null;
        return all().get(id.toLowerCase(Locale.ROOT));
    }

    public boolean canAccess(Player player, Settings.ChannelDef def) {
        if (def == null) return false;
        if (def.id().equals("force") ? !player.hasPermission(def.permission()) : !Perms.has(player, def.permission())) return false;
        if (plugin.storage().isChannelBanned(player.getUniqueId(), def.id())) return false;
        if (!meetsConditions(player, def.id())) return false;
        if (isSpying(player) && def.isPrivate()) return true;
        if (isOwner(player, def.id()) || isAdmin(player, def.id())) return true;
        if (!def.isPrivate()) return true;
        if (def.password() != null && !def.password().isBlank()) {
            return plugin.storage().hasChannelAccess(player.getUniqueId(), def.id());
        }
        return Perms.has(player, def.permission());
    }

    public boolean joinWithPassword(Player player, String channel, String password) {
        Settings.ChannelDef def = get(channel);
        if (def == null) throw new IllegalArgumentException("未知频道");
        if (plugin.storage().isChannelBanned(player.getUniqueId(), def.id())) {
            throw new IllegalStateException(Lang.get().raw("msg.channel-banned", "你已被禁止进入该频道"));
        }
        if (!Perms.has(player, def.permission())) throw new IllegalStateException(Lang.get().raw("msg.no-permission", "没有权限"));
        if (!meetsConditions(player, def.id())) throw new IllegalStateException("未满足频道加入条件");
        if (def.password() != null && !def.password().isBlank() && !def.password().equals(password)) {
            throw new IllegalStateException(Lang.get().raw("msg.bad-password", "密码错误"));
        }
        plugin.storage().grantChannelAccess(player.getUniqueId(), def.id());
        setActive(player, def.id());
        return true;
    }

    public boolean needsPasswordToJoin(Player player, Settings.ChannelDef def) {
        if (player == null || def == null || !def.isPrivate()) return false;
        if (def.password() == null || def.password().isBlank()) return false;
        return !canAccess(player, def) && !plugin.storage().isChannelBanned(player.getUniqueId(), def.id());
    }

    /** All configured conditions must pass. Applies to both built-in and custom channels. */
    public boolean meetsConditions(Player player, String channelId) {
        ConfigurationSection rules = plugin.getConfig().getConfigurationSection("channel-conditions." + channelId);
        if (rules == null) return true;
        String group = rules.getString("group", "");
        if (!group.isBlank() && !plugin.settings().group(player).id().equalsIgnoreCase(group)) return false;
        String title = rules.getString("title", "");
        if (!title.isBlank() && !plugin.storage().ownedTitles(player.getUniqueId()).contains(title.toLowerCase(Locale.ROOT))) return false;
        int minutes = rules.getInt("playtime-minutes", 0);
        if (minutes > 0 && player.getStatistic(Statistic.PLAY_ONE_MINUTE) / 1200 < minutes) return false;
        String permission = rules.getString("permission", "");
        return permission.isBlank() || Perms.has(player, permission);
    }

    public String active(Player player) {
        String saved = plugin.storage().getActiveChannel(player.getUniqueId());
        Set<String> targets = speaking(player);
        return saved != null && targets.contains(saved) ? saved : targets.stream().findFirst().orElse("");
    }

    public void setActive(Player player, String channel) {
        String id = channel.toLowerCase(Locale.ROOT);
        setSpeak(player, id, true);
        Settings.ChannelDef def = get(id);
        if (def != null && mayListen(player, def) && !listening(player).contains(id)) {
            Set<String> selected = listening(player);
            selected.add(id);
            plugin.storage().setListening(player.getUniqueId(), persistedSelection(selected));
        }
        plugin.storage().setActiveChannel(player.getUniqueId(), id);
    }

    private boolean mayListen(Player player, Settings.ChannelDef def) {
        return def.id().equals("force")
                || (plugin.runtime() == null || !plugin.runtime().isListenDenied(def.id(), player.getUniqueId())) && canAccess(player, def);
    }

    public Set<String> listening(Player player) {
        Set<String> saved = plugin.storage().getListening(player.getUniqueId());
        Set<String> result = new HashSet<>();
        for (Settings.ChannelDef def : all().values()) {
            if (mayListen(player, def) && (plugin.settings().isForcedChannel(def.id())
                    || (saved.isEmpty() ? def.listenDefault() : saved.contains(def.id())))) {
                result.add(def.id());
            }
        }
        return result;
    }

    public void setListen(Player player, String channel, boolean on) {
        String id = channel.toLowerCase(Locale.ROOT);
        Settings.ChannelDef def = get(id);
        if (def == null) throw new IllegalArgumentException("未知频道");
        if (!on && plugin.settings().isForcedChannel(id)) {
            throw new IllegalStateException("频道 " + id + " 为强制收听，不能关闭");
        }
        if (on && !mayListen(player, def)) throw new IllegalStateException("没有收听权限");
        Set<String> selected = listening(player);
        if (on) selected.add(id);
        else selected.remove(id);
        plugin.storage().setListening(player.getUniqueId(), persistedSelection(selected));
    }

    public Set<String> speaking(Player player) {
        Set<String> saved = plugin.storage().getSpeaking(player.getUniqueId());
        if (saved.isEmpty()) return defaultSpeakingAll(player);
        Set<String> result = new java.util.LinkedHashSet<>();
        for (Settings.ChannelDef def : all().values()) {
            if (saved.contains(def.id()) && canAccess(player, def)) result.add(def.id());
        }
        return result;
    }

    public Set<String> defaultSpeakingAll(Player player) {
        Set<String> result = new java.util.LinkedHashSet<>();
        for (Settings.ChannelDef def : all().values()) {
            if (def.listenDefault() && !plugin.settings().isForcedChannel(def.id()) && canAccess(player, def)) {
                result.add(def.id());
            }
        }
        String active = plugin.storage().getActiveChannel(player.getUniqueId());
        Settings.ChannelDef def = active == null || active.isBlank() ? null : get(active);
        if (def != null && canAccess(player, def)) result.add(def.id());
        return result;
    }

    private static Set<String> persistedSelection(Set<String> selected) {
        return selected.isEmpty() ? Set.of(EMPTY_SELECTION) : selected;
    }

    public void setSpeak(Player player, String channel, boolean on) {
        String id = channel.toLowerCase(Locale.ROOT);
        Settings.ChannelDef def = get(id);
        if (def == null) throw new IllegalArgumentException("未知频道");
        if (on && !canAccess(player, def)) throw new IllegalStateException("没有发言权限");
        Set<String> selected = speaking(player);
        if (on) selected.add(id);
        else selected.remove(id);
        plugin.storage().setSpeaking(player.getUniqueId(), persistedSelection(selected));
        if (!on && id.equals(plugin.storage().getActiveChannel(player.getUniqueId()))) {
            plugin.storage().setActiveChannel(player.getUniqueId(), "");
        }
    }

    /** 下一个可用频道 id：c1、c2… */
    public String nextAutoId() {
        for (int i = 1; i < 10000; i++) {
            String key = "c" + i;
            if (get(key) == null) return key;
        }
        return "c" + System.currentTimeMillis();
    }

    public String create(Player creator, String id, String display, boolean crossServer, boolean isPrivate, String password) {
        if (creator == null) {
            return create(id, display, crossServer, isPrivate, password);
        }
        if (!Perms.has(creator, "goodchat.channel.create")) {
            throw new IllegalStateException(Lang.get().raw("msg.no-permission", "没有权限"));
        }
        if (crossServer && !Perms.has(creator, "goodchat.channel.cross")) {
            throw new IllegalStateException("没有跨服频道权限 (goodchat.channel.cross)");
        }
        String key = normalizeIdOrAuto(id);
        if (plugin.settings().channels().containsKey(key)) {
            throw new IllegalStateException(Lang.get().raw("msg.channel-builtin", "不能覆盖配置里的内置频道"));
        }
        // 显示名可中文 + MiniMessage 彩色；空则用 id
        String disp = display == null || display.isBlank() ? key : display;
        plugin.storage().upsertChannel(new Storage.ChannelRow(
                key, disp, "goodchat.channel." + key, false, crossServer, isPrivate,
                password == null ? "" : password, creator.getUniqueId().toString()));
        invalidateCache();
        plugin.storage().grantChannelAccess(creator.getUniqueId(), key);
        setActive(creator, key);
        return key;
    }

    /** 自定义频道切换跨服；配置内置频道请改 config.yml。 */
    public void setCrossServer(Player actor, String channelId, boolean cross) {
        String key = channelId.toLowerCase(Locale.ROOT);
        if (plugin.settings().channels().containsKey(key)) {
            throw new IllegalStateException("配置内置频道请改 config.yml 的 cross-server");
        }
        Storage.ChannelRow row = customChannels().get(key);
        if (row == null) throw new IllegalStateException("频道不存在");
        if (!canManage(actor, key)) {
            throw new IllegalStateException(Lang.get().raw("msg.no-permission", "没有权限"));
        }
        if (cross && !Perms.has(actor, "goodchat.channel.cross")) {
            throw new IllegalStateException("没有跨服频道权限 (goodchat.channel.cross)");
        }
        plugin.storage().upsertChannel(new Storage.ChannelRow(
                row.id(), row.display(), row.permission(), row.listenDefault(), cross,
                row.isPrivate(), row.password() == null ? "" : row.password(),
                row.ownerUuid() == null ? "" : row.ownerUuid()));
        invalidateCache();
    }

    /** @deprecated 无创建者；优先用 create(Player,...) */
    @Deprecated
    public String create(String id, String display, boolean crossServer, boolean isPrivate, String password) {
        String key = normalizeIdOrAuto(id);
        if (plugin.settings().channels().containsKey(key)) {
            throw new IllegalStateException(Lang.get().raw("msg.channel-builtin", "不能覆盖配置里的内置频道"));
        }
        String disp = display == null || display.isBlank() ? key : display;
        plugin.storage().upsertChannel(new Storage.ChannelRow(
                key, disp, "goodchat.channel." + key, false, crossServer, isPrivate,
                password == null ? "" : password, ""));
        invalidateCache();
        return key;
    }

    /** 空或非法 → 自动 c1/c2…；合法英文 id 原样使用。 */
    private String normalizeIdOrAuto(String id) {
        if (id == null || id.isBlank()) return nextAutoId();
        String key = id.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_\\-]", "");
        if (key.isBlank() || key.length() > 32) return nextAutoId();
        if (get(key) != null) {
            throw new IllegalStateException("频道 id 已存在: " + key);
        }
        return key;
    }

    public void deleteCustom(Player actor, String id) {
        if (actor != null && !canDeleteBy(actor, id)) {
            throw new IllegalStateException(Lang.get().raw("msg.no-permission", "没有权限删除此频道"));
        }
        deleteCustom(id);
    }

    public void deleteCustom(String id) {
        String key = id.toLowerCase(Locale.ROOT);
        if (plugin.settings().isForcedChannel(key)) {
            throw new IllegalStateException("强制频道不能删除: " + key);
        }
        // 配置内置但非强制（如 trade/staff）→ 写入 runtime 禁用
        if (plugin.settings().channels().containsKey(key)) {
            if (plugin.runtime() == null) {
                throw new IllegalStateException(Lang.get().raw("msg.channel-builtin", "不能删除配置内置频道"));
            }
            plugin.runtime().disableChannel(key);
            invalidateCache();
            return;
        }
        plugin.storage().deleteChannel(key);
        invalidateCache();
    }

    public boolean canDelete(String id) {
        String key = id.toLowerCase(Locale.ROOT);
        if (plugin.settings().isForcedChannel(key)) return false;
        return plugin.settings().channels().containsKey(key)
                || customChannels().containsKey(key);
    }

    public boolean canDeleteBy(Player actor, String id) {
        if (actor == null || !canDelete(id)) return false;
        return isOwner(actor, id)
                || Perms.has(actor, "goodchat.channel.delete")
                || Perms.has(actor, "goodchat.admin");
    }

    public boolean isOwner(Player player, String channelId) {
        String owner = plugin.storage().getChannelOwner(channelId);
        return owner != null && owner.equalsIgnoreCase(player.getUniqueId().toString());
    }

    public boolean isAdmin(Player player, String channelId) {
        return plugin.storage().getChannelAdmins(channelId).contains(player.getUniqueId());
    }

    public boolean canManage(Player player, String channelId) {
        if (Perms.has(player, "goodchat.admin")) return true;
        if (plugin.settings().channels().containsKey(channelId.toLowerCase(Locale.ROOT))) return false;
        return isOwner(player, channelId) || isAdmin(player, channelId);
    }

    public String ownerName(String channelId) {
        String owner = plugin.storage().getChannelOwner(channelId);
        if (owner == null || owner.isBlank()) return "";
        try {
            UUID id = UUID.fromString(owner);
            Player p = Bukkit.getPlayer(id);
            if (p != null) return p.getName();
            String name = Bukkit.getOfflinePlayer(id).getName();
            return name == null ? owner.substring(0, 8) : name;
        } catch (Exception e) {
            return owner;
        }
    }

    public Set<String> adminNames(String channelId) {
        return plugin.storage().getChannelAdmins(channelId).stream().map(id -> {
            Player p = Bukkit.getPlayer(id);
            if (p != null) return p.getName();
            String name = Bukkit.getOfflinePlayer(id).getName();
            return name == null ? id.toString().substring(0, 8) : name;
        }).collect(Collectors.toCollection(java.util.LinkedHashSet::new));
    }

    public void addAdmin(Player actor, String channel, UUID target) {
        if (!isOwner(actor, channel) && !Perms.has(actor, "goodchat.admin")) {
            throw new IllegalStateException("仅频道主可添加管理员");
        }
        plugin.storage().setChannelAdmin(channel, target, true);
        plugin.storage().grantChannelAccess(target, channel);
    }

    public void removeAdmin(Player actor, String channel, UUID target) {
        if (!isOwner(actor, channel) && !Perms.has(actor, "goodchat.admin")) {
            throw new IllegalStateException("仅频道主可移除管理员");
        }
        plugin.storage().setChannelAdmin(channel, target, false);
    }

    public boolean canHear(Player viewer, String channelId, UUID senderId) {
        if (viewer == null || channelId == null) return false;
        String cid = channelId.toLowerCase(Locale.ROOT);
        Settings.ChannelDef def = get(cid);
        if (def == null) return false;
        if (def.id().equals("force")) return true;
        if (plugin.runtime() != null && plugin.runtime().isListenDenied(def.id(), viewer.getUniqueId())) return false;
        if (senderId != null && plugin.settings().featureMute() && plugin.storage().isMuted(viewer.getUniqueId(), senderId)) return false;
        if (isSpying(viewer) && def.isPrivate()) return true;
        return mayListen(viewer, def) && (listening(viewer).contains(def.id()) || isSpying(viewer));
    }

    public boolean isSpying(Player player) {
        Long until = spyUntil.get(player.getUniqueId());
        return until != null && until > System.currentTimeMillis();
    }

    public void requestSpy(Player admin) {
        if (!Perms.has(admin, "goodchat.admin")) throw new IllegalStateException("no permission");
        if (!plugin.settings().spyRequiresConsole()) {
            approveSpy(admin.getUniqueId());
            return;
        }
        pendingSpy.put(admin.getUniqueId(), admin.getName());
        plugin.getLogger().warning("[强看] " + admin.getName() + " 申请查看私密频道。控制台: /gchat spy approve " + admin.getName());
    }

    public void approveSpy(UUID adminId) {
        spyUntil.put(adminId, System.currentTimeMillis() + plugin.settings().spySeconds() * 1000L);
        pendingSpy.remove(adminId);
    }

    public void requestChannelBan(Player staff, String channel, UUID target) {
        if (plugin.settings().channelBanRequiresConsole()) {
            pendingChannelBan.put(target, channel.toLowerCase(Locale.ROOT));
            plugin.getLogger().warning("[频道封禁] " + staff.getName() + " 申请封禁 "
                    + target + " @ " + channel + "。控制台: /gchat channelban approve <uuid>");
            return;
        }
        plugin.storage().setChannelBanned(target, channel, true);
    }

    public void approveChannelBan(UUID target) {
        String ch = pendingChannelBan.remove(target);
        if (ch != null) plugin.storage().setChannelBanned(target, ch, true);
    }

    public void requestChatBan(Player staff, UUID target, boolean ban) {
        if (plugin.settings().muteChatRequiresConsole()) {
            pendingChatBan.put(target, ban);
            plugin.getLogger().warning("[聊天封禁] " + staff.getName() + " 申请 "
                    + (ban ? "封禁" : "解封") + " " + target + "。控制台: /gchat chatban approve <uuid>");
            return;
        }
        plugin.storage().setChatBanned(target, ban);
    }

    public void approveChatBan(UUID target) {
        Boolean ban = pendingChatBan.remove(target);
        if (ban != null) plugin.storage().setChatBanned(target, ban);
    }
}
