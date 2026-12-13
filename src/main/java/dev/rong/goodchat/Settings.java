package dev.rong.goodchat;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class Settings {
    private String serverId = "lobby";
    private String storageType = "sqlite";
    private String sqliteFile = "goodchat.db";
    private String tablePrefix = "goodchat_";
    private String mysqlHost = "127.0.0.1";
    private int mysqlPort = 3306;
    private String mysqlDatabase = "goodchat";
    private String mysqlUser = "root";
    private String mysqlPassword = "";

    private String formatPrefix = "<gray>[</gray>%channel%<gray>]</gray> %title%";
    private String formatName = "<white>%nickname%";
    private String formatMessage = "<gray>: <white>%message%";
    private String hoverPrefix = "<gray>频道: <white>%channel%";
    private String hoverName = "<white>%player%";
    private String hoverMessage = "<gray>服务器: <white>%server%";

    private boolean joinLeaveEnabled = true;
    private String joinFormat = "<gray>[+] <white>%nickname%";
    private String quitFormat = "<gray>[-] <dark_gray>%nickname%";

    private boolean welcomeEnabled = true;
    private boolean welcomeFixed;
    private int welcomeDelayTicks = 20;
    private final List<String> welcomeLines = new ArrayList<>();

    private boolean scheduledEnabled = true;
    private boolean scheduledFixed;
    private boolean scheduledLogConsole;
    private String scheduledManualPrefix = "<gold>[公告] </gold>";
    private final List<ScheduledMessage> scheduledMessages = new ArrayList<>();
    private final List<ScheduledGroup> scheduledGroups = new ArrayList<>();
    /** 不可关闭听/发的频道，默认仅 global */
    private final List<ChatGroup> chatGroups = new ArrayList<>();
    private final List<String> forcedChannelIds = new ArrayList<>();

    private final Map<String, ChannelDef> channels = new LinkedHashMap<>();
    private final Map<String, MegaphoneDef> megaphones = new LinkedHashMap<>();
    private final Map<String, TitleDef> builtinTitles = new LinkedHashMap<>();
    private final Map<String, CrossCommandDef> crossCommands = new LinkedHashMap<>();
    private final Map<String, String> emotes = new LinkedHashMap<>();
    private final List<LevelRank> levelRanks = new ArrayList<>();
    private final List<TitleRule> titleRules = new ArrayList<>();
    private boolean titleRulesEnabled = true;
    private boolean titleRulesNotify = true;
    /** true = 获取条件只能在 config.yml 改，界面不可编辑 */
    private boolean titleRulesFixed;
    private int maxEquippedTitles = 3;
    private final List<String> titlePriority = new ArrayList<>();
    private final List<String> filterWords = new ArrayList<>();

    private boolean filterEnabled = true;
    private String filterAction = "replace";
    private String filterReplacement = "***";
    /** true = OP/管理员也不能发违禁词（忽略 goodchat.bypass.filter）；false = 可随便发 */
    private boolean filterOpStrict = true;
    /** 违规累计处置（仅在 filter.enabled 为 true 时生效） */
    private boolean filterViolationsEnabled = true;
    private int filterViolationThreshold = 3;
    private int filterViolationWindowSeconds = 600;
    private String filterViolationCommand = "ban %player% 多次发送违禁词";
    private boolean filterViolationResetOnPunish = true;
    private boolean filterViolationNotify = true;

    private boolean antiSpamEnabled = true;
    private long antiSpamIntervalMs = 800;
    private int antiSpamMaxRepeat = 3;
    private boolean antiSpamSimilar = true;

    private boolean historyEnabled = true;
    private int historyKeep = 200;
    private int historyPerChannel = 100;

    private boolean pmEnabled = true;
    private String pmFormat = "<gray>[私聊] <white>%from% <gray>→ <white>%to%<gray>: <white>%message%";
    private String pmSpyFormat = "<dark_gray>[间谍] <gray>%from% → %to%: %message%";
    /** 目标不在本服时，把私聊转发到跨服桥。 */
    private boolean pmCrossServer = true;

    private boolean reportEnabled = true;
    private String reportCommand = "gchat reportlocal %target% %reason%";
    private String reportCommandNoTarget = "gchat reportlocal %reason%";
    private int reportKeep = 200;

    private boolean mentionEnabled = true;
    private String mentionSound = "ENTITY_EXPERIENCE_ORB_PICKUP";
    private String mentionHighlight = "<yellow><bold>@%name%</bold></yellow>";
    /** @提醒默认显示：chat(默认，保持原来的聊天提醒) / title / subtitle / actionbar / chat_title / all 等 */
    private String mentionDisplay = "chat";
    private String mentionTitleFormat = "<yellow>%player% 提到了你";
    private String mentionSubtitleFormat = "<gray>在聊天中 @ 了你";

    private boolean itemShowEnabled = true;
    private String itemToken = "[i]";
    private String itemFormat = "<aqua>[%item%]</aqua>";

    private boolean emotesEnabled = true;
    private boolean nicknameEnabled = true;
    private int nicknameMax = 24;
    private boolean nicknameMini = true;
    private String nicknamePerm = "goodchat.nick";

    private boolean luckpermsPrefix = true;
    private boolean luckpermsSuffix = true;
    private String papiPrefix = "%vault_prefix%";
    private String papiSuffix = "%vault_suffix%";

    private boolean economyEnabled;
    private boolean levelsEnabled = true;

    private boolean spyRequiresConsole = true;
    private int spySeconds = 300;
    private boolean muteChatRequiresConsole;
    private boolean channelBanRequiresConsole = true;

    private boolean redisEnabled;
    private String redisHost = "127.0.0.1";
    private int redisPort = 6379;
    private String redisPassword = "";
    private String redisChannel = "goodchat:bridge";

    private boolean peersEnabled;
    private String peersKey = "change-me";
    private boolean peersListen = true;
    private int peersPort = 25772;
    /** 收到跨服 CMD 事件时，只允许这些前缀的命令在控制台执行（安全白名单）。 */
    private final List<String> crossCommandAllow = new ArrayList<>(List.of(
            "say", "broadcast", "title", "actionbar", "tell", "msg", "w", "playsound", "eco"));
    private final List<Peer> peers = new ArrayList<>();

    private boolean preferDialog = true;
    private boolean featureMute = true;
    private boolean featureChannels = true;
    private boolean featureMegaphones = true;
    private boolean featureTitles = true;
    private boolean featureFilter = true;
    private boolean featureBridge = true;
    private boolean securityLockEnabled = true;
    private int securityLockUnlockSeconds = 60;
    private boolean securityLockAutoGenerate = true;
    private boolean securityLockBlockCommands = true;
    private boolean securityLockAutoReenable = true;

    public void read(FileConfiguration config) {
        serverId = config.getString("server-id", "lobby");
        ConfigurationSection storage = config.getConfigurationSection("storage");
        if (storage != null) {
            storageType = storage.getString("type", "sqlite");
            sqliteFile = storage.getString("sqlite-file", "goodchat.db");
            tablePrefix = storage.getString("table-prefix", "goodchat_");
            ConfigurationSection mysql = storage.getConfigurationSection("mysql");
            if (mysql != null) {
                mysqlHost = mysql.getString("host", "127.0.0.1");
                mysqlPort = mysql.getInt("port", 3306);
                mysqlDatabase = mysql.getString("database", "goodchat");
                mysqlUser = mysql.getString("user", "root");
                mysqlPassword = mysql.getString("password", "");
            }
        }
        ConfigurationSection format = config.getConfigurationSection("format");
        if (format != null) {
            formatPrefix = format.getString("prefix", formatPrefix);
            formatName = format.getString("name", formatName);
            formatMessage = format.getString("message", formatMessage);
            ConfigurationSection hover = format.getConfigurationSection("hover");
            if (hover != null) {
                hoverPrefix = hover.getString("prefix", hoverPrefix);
                hoverName = hover.getString("name", hoverName);
                hoverMessage = hover.getString("message", hoverMessage);
            }
        }
        ConfigurationSection jl = config.getConfigurationSection("join-leave");
        if (jl != null) {
            joinLeaveEnabled = jl.getBoolean("enabled", true);
            joinFormat = jl.getString("join", joinFormat);
            quitFormat = jl.getString("quit", quitFormat);
        }
        welcomeLines.clear();
        ConfigurationSection welcome = config.getConfigurationSection("welcome");
        if (welcome != null) {
            welcomeEnabled = welcome.getBoolean("enabled", true);
            welcomeFixed = welcome.getBoolean("fixed", false);
            welcomeDelayTicks = Math.max(0, welcome.getInt("delay-ticks", 20));
            welcomeLines.addAll(welcome.getStringList("lines"));
        } else {
            welcomeEnabled = false;
        }
        scheduledMessages.clear();
        scheduledGroups.clear();
        ConfigurationSection sched = config.getConfigurationSection("scheduled-messages");
        if (sched != null) {
            scheduledEnabled = sched.getBoolean("enabled", true);
            scheduledFixed = sched.getBoolean("fixed", false);
            scheduledLogConsole = sched.getBoolean("log-console", false);
            scheduledManualPrefix = sched.getString("manual-prefix", scheduledManualPrefix);
            for (Map<?, ?> map : sched.getMapList("messages")) {
                ScheduledMessage m = parseScheduledMessage(map);
                if (m != null) scheduledMessages.add(m);
            }
            ConfigurationSection groups = sched.getConfigurationSection("groups");
            if (groups != null) {
                for (String gid : groups.getKeys(false)) {
                    ConfigurationSection g = groups.getConfigurationSection(gid);
                    if (g == null) continue;
                    List<String> lines = g.getStringList("messages");
                    if (lines.isEmpty()) continue;
                    scheduledGroups.add(new ScheduledGroup(
                            gid,
                            Math.max(10, g.getInt("interval-seconds", 180)),
                            Math.max(0, g.getInt("delay-seconds", 30)),
                            g.getString("mode", "round-robin"),
                            g.getString("channel", ""),
                            g.getString("permission", ""),
                            g.getString("prefix", ""),
                            new ArrayList<>(lines),
                            g.getString("display", "chat")
                    ));
                }
            }
        } else {
            scheduledEnabled = false;
        }
        channels.clear();
        ConfigurationSection ch = config.getConfigurationSection("channels");
        if (ch != null) {
            for (String id : ch.getKeys(false)) {
                ConfigurationSection s = ch.getConfigurationSection(id);
                if (s == null) continue;
                channels.put(id.toLowerCase(Locale.ROOT), new ChannelDef(
                        id.toLowerCase(Locale.ROOT),
                        s.getString("display", id),
                        s.getString("permission", "goodchat.channel." + id),
                        s.getBoolean("listen-default", false),
                        s.getBoolean("cross-server", false),
                        s.getString("format-override", ""),
                        s.getBoolean("private", false),
                        s.getString("password", "")
                ));
            }
        }
        if (channels.isEmpty()) {
            channels.put("global", new ChannelDef("global", "<green>全局", "goodchat.channel.global", true, true, "", false, ""));
        }
        channels.putIfAbsent("force", new ChannelDef("force", "<red>强制频道", "goodchat.channel.force", false, false, "", false, ""));
        chatGroups.clear();
        ConfigurationSection groups = config.getConfigurationSection("chat-groups");
        if (groups != null) {
            for (String id : groups.getKeys(false)) {
                ConfigurationSection group = groups.getConfigurationSection(id);
                if (group == null) continue;
                chatGroups.add(new ChatGroup(id.toLowerCase(Locale.ROOT), group.getString("display", id),
                        group.getString("permission", ""), group.getStringList("players")));
            }
        }
        forcedChannelIds.clear();
        forcedChannelIds.add("force");
        for (String id : config.getStringList("channels-forced")) {
            String key = id.strip().toLowerCase(Locale.ROOT);
            if (!key.equals("global") && !forcedChannelIds.contains(key) && channels.containsKey(key)) {
                forcedChannelIds.add(key);
            }
        }
        megaphones.clear();
        ConfigurationSection mega = config.getConfigurationSection("megaphones");
        if (mega != null) {
            for (String id : mega.getKeys(false)) {
                ConfigurationSection s = mega.getConfigurationSection(id);
                if (s == null) continue;
                megaphones.put(id.toLowerCase(Locale.ROOT), new MegaphoneDef(
                        id.toLowerCase(Locale.ROOT),
                        s.getString("display", id),
                        s.getString("permission", "goodchat.shout." + id),
                        s.getInt("cooldown", 60),
                        s.getDouble("cost", 0),
                        s.getBoolean("cross-server", false),
                        s.getString("format", "<gold>[喇叭]</gold> %player%: %message%")
                ));
            }
        }
        economyEnabled = config.getBoolean("economy.enabled", false);
        ConfigurationSection filter = config.getConfigurationSection("filter");
        if (filter != null) {
            filterEnabled = filter.getBoolean("enabled", true);
            filterAction = filter.getString("action", "replace");
            filterReplacement = filter.getString("replacement", "***");
            filterOpStrict = filter.getBoolean("op-strict", filterOpStrict);
            ConfigurationSection vio = filter.getConfigurationSection("violations");
            if (vio != null) {
                filterViolationsEnabled = vio.getBoolean("enabled", true);
                filterViolationThreshold = Math.max(1, vio.getInt("threshold", 3));
                filterViolationWindowSeconds = Math.max(0, vio.getInt("window-seconds", 600));
                filterViolationCommand = vio.getString("command", filterViolationCommand);
                filterViolationResetOnPunish = vio.getBoolean("reset-on-punish", true);
                filterViolationNotify = vio.getBoolean("notify", true);
            }
            filterWords.clear();
            filterWords.addAll(filter.getStringList("words"));
        }
        ConfigurationSection spam = config.getConfigurationSection("anti-spam");
        if (spam != null) {
            antiSpamEnabled = spam.getBoolean("enabled", true);
            antiSpamIntervalMs = spam.getLong("min-interval-ms", 800);
            antiSpamMaxRepeat = spam.getInt("max-repeat", 3);
            antiSpamSimilar = spam.getBoolean("similar-block", true);
        }
        ConfigurationSection hist = config.getConfigurationSection("history");
        if (hist != null) {
            historyEnabled = hist.getBoolean("enabled", true);
            historyKeep = hist.getInt("keep", 200);
            historyPerChannel = hist.getInt("per-channel", 100);
        }
        ConfigurationSection pm = config.getConfigurationSection("private-message");
        if (pm != null) {
            pmEnabled = pm.getBoolean("enabled", true);
            pmCrossServer = pm.getBoolean("cross-server", pmCrossServer);
            pmFormat = pm.getString("format", pmFormat);
            pmSpyFormat = pm.getString("spy-format", pmSpyFormat);
        }
        ConfigurationSection report = config.getConfigurationSection("report");
        if (report != null) {
            reportEnabled = report.getBoolean("enabled", true);
            reportCommand = report.getString("command", reportCommand);
            reportCommandNoTarget = report.getString("command-no-target", reportCommandNoTarget);
            reportKeep = Math.max(20, report.getInt("keep", reportKeep));
        }
        ConfigurationSection mention = config.getConfigurationSection("mention");
        if (mention != null) {
            mentionEnabled = mention.getBoolean("enabled", true);
            mentionSound = mention.getString("sound", mentionSound);
            mentionHighlight = mention.getString("highlight", mentionHighlight);
            mentionDisplay = mention.getString("display", mentionDisplay);
            mentionTitleFormat = mention.getString("title-format", mentionTitleFormat);
            mentionSubtitleFormat = mention.getString("subtitle-format", mentionSubtitleFormat);
        }
        ConfigurationSection item = config.getConfigurationSection("item-show");
        if (item != null) {
            itemShowEnabled = item.getBoolean("enabled", true);
            itemToken = item.getString("token", "[i]");
            itemFormat = item.getString("format", itemFormat);
        }
        emotes.clear();
        ConfigurationSection em = config.getConfigurationSection("emotes");
        if (em != null) {
            emotesEnabled = em.getBoolean("enabled", true);
            ConfigurationSection map = em.getConfigurationSection("map");
            if (map != null) {
                for (String k : map.getKeys(false)) {
                    emotes.put(k, map.getString(k, k));
                }
            }
        }
        ConfigurationSection nick = config.getConfigurationSection("nickname");
        if (nick != null) {
            nicknameEnabled = nick.getBoolean("enabled", true);
            nicknameMax = nick.getInt("max-length", 24);
            nicknameMini = nick.getBoolean("allow-minimessage", true);
            nicknamePerm = nick.getString("permission", "goodchat.nick");
        }
        titlePriority.clear();
        builtinTitles.clear();
        ConfigurationSection titles = config.getConfigurationSection("titles");
        if (titles != null) {
            titlePriority.addAll(titles.getStringList("priority"));
            maxEquippedTitles = Math.max(1, titles.getInt("max-equipped", 3));
            luckpermsPrefix = titles.getBoolean("luckperms-prefix", true);
            luckpermsSuffix = titles.getBoolean("luckperms-suffix", true);
            papiPrefix = titles.getString("papi-prefix", papiPrefix);
            papiSuffix = titles.getString("papi-suffix", papiSuffix);
            ConfigurationSection builtins = titles.getConfigurationSection("builtins");
            if (builtins != null) {
                for (String id : builtins.getKeys(false)) {
                    ConfigurationSection s = builtins.getConfigurationSection(id);
                    if (s == null) continue;
                    builtinTitles.put(id.toLowerCase(Locale.ROOT), new TitleDef(
                            id.toLowerCase(Locale.ROOT), s.getString("display", id),
                            s.getString("hover", ""), s.getString("permission", "")));
                }
            }
        }
        if (titlePriority.isEmpty()) {
            titlePriority.addAll(List.of("equipped", "luckperms", "placeholderapi"));
        }
        levelRanks.clear();
        ConfigurationSection levels = config.getConfigurationSection("levels");
        if (levels != null) {
            levelsEnabled = levels.getBoolean("enabled", true);
            for (Map<?, ?> map : levels.getMapList("ranks")) {
                Object id = map.get("id");
                Object th = map.get("threshold");
                Object title = map.get("title");
                Object display = map.get("display");
                if (id == null || th == null || title == null) continue;
                int threshold = th instanceof Number n ? n.intValue() : Integer.parseInt(String.valueOf(th));
                levelRanks.add(new LevelRank(String.valueOf(id), threshold, String.valueOf(title),
                        display == null ? String.valueOf(id) : String.valueOf(display)));
            }
        }
        titleRules.clear();
        ConfigurationSection rulesSec = config.getConfigurationSection("title-rules");
        if (rulesSec != null) {
            titleRulesEnabled = rulesSec.getBoolean("enabled", true);
            titleRulesNotify = rulesSec.getBoolean("notify", true);
            titleRulesFixed = rulesSec.getBoolean("fixed", false);
            for (Map<?, ?> map : rulesSec.getMapList("rules")) {
                TitleRule rule = parseTitleRule(map);
                if (rule != null) titleRules.add(rule);
            }
        }
        ConfigurationSection mod = config.getConfigurationSection("moderation");
        if (mod != null) {
            spyRequiresConsole = mod.getBoolean("spy-requires-console", true);
            spySeconds = mod.getInt("spy-seconds", 300);
            muteChatRequiresConsole = mod.getBoolean("mute-chat-requires-console", false);
            channelBanRequiresConsole = mod.getBoolean("channel-ban-requires-console", true);
        }
        ConfigurationSection cross = config.getConfigurationSection("cross-server");
        if (cross != null) {
            ConfigurationSection redis = cross.getConfigurationSection("redis");
            if (redis != null) {
                redisEnabled = redis.getBoolean("enabled", false);
                redisHost = redis.getString("host", "127.0.0.1");
                redisPort = redis.getInt("port", 6379);
                redisPassword = redis.getString("password", "");
                redisChannel = redis.getString("channel", "goodchat:bridge");
            }
            ConfigurationSection peersSec = cross.getConfigurationSection("peers");
            if (peersSec != null) {
                peersEnabled = peersSec.getBoolean("enabled", false);
                peersKey = peersSec.getString("key", "change-me");
                peersListen = peersSec.getBoolean("listen", true);
                peersPort = peersSec.getInt("port", 25772);
                peers.clear();
                for (Map<?, ?> map : peersSec.getMapList("list")) {
                    Object host = map.get("host");
                    Object port = map.get("port");
                    Object key = map.get("key");
                    if (host == null) continue;
                    int p = port instanceof Number n ? n.intValue() : 25772;
                    peers.add(new Peer(String.valueOf(host), p, key == null ? peersKey : String.valueOf(key)));
                }
            }
            List<String> allow = cross.getStringList("command-allow");
            if (!allow.isEmpty()) {
                crossCommandAllow.clear();
                for (String raw : allow) {
                    if (raw != null && !raw.isBlank()) {
                        crossCommandAllow.add(raw.trim().toLowerCase(Locale.ROOT));
                    }
                }
            }
        }
        crossCommands.clear();
        ConfigurationSection cmds = config.getConfigurationSection("cross-commands");
        if (cmds != null) {
            for (String id : cmds.getKeys(false)) {
                ConfigurationSection s = cmds.getConfigurationSection(id);
                if (s == null) continue;
                crossCommands.put(id.toLowerCase(Locale.ROOT), new CrossCommandDef(
                        id.toLowerCase(Locale.ROOT),
                        s.getString("permission", "goodchat.cross." + id),
                        s.getString("remote", "")));
            }
        }
        preferDialog = config.getBoolean("ui.prefer-dialog", true);
        ConfigurationSection features = config.getConfigurationSection("features");
        if (features != null) {
            featureMute = features.getBoolean("mute-players", true);
            featureChannels = features.getBoolean("channels", true);
            featureMegaphones = features.getBoolean("megaphones", true);
            featureTitles = features.getBoolean("titles", true);
            featureFilter = features.getBoolean("filter", true);
            featureBridge = features.getBoolean("bridge", true);
            securityLockEnabled = features.getBoolean("security-lock", true);
            pmEnabled = features.getBoolean("private-message", pmEnabled);
            historyEnabled = features.getBoolean("history", historyEnabled);
            emotesEnabled = features.getBoolean("emotes", emotesEnabled);
            nicknameEnabled = features.getBoolean("nickname", nicknameEnabled);
            levelsEnabled = features.getBoolean("levels", levelsEnabled);
            antiSpamEnabled = features.getBoolean("anti-spam", antiSpamEnabled);
            reportEnabled = features.getBoolean("report", reportEnabled);
            joinLeaveEnabled = features.getBoolean("join-leave", joinLeaveEnabled);
            economyEnabled = features.getBoolean("economy", economyEnabled) && config.getBoolean("economy.enabled", economyEnabled);
            welcomeEnabled = features.getBoolean("welcome", welcomeEnabled);
            scheduledEnabled = features.getBoolean("scheduled-messages", scheduledEnabled)
                    && config.getBoolean("scheduled-messages.enabled", scheduledEnabled);
        }
        ConfigurationSection lock = config.getConfigurationSection("security-lock");
        if (lock != null) {
            securityLockUnlockSeconds = Math.max(5, lock.getInt("unlock-seconds", 60));
            securityLockAutoGenerate = lock.getBoolean("auto-generate", true);
            securityLockBlockCommands = lock.getBoolean("block-commands", true);
            securityLockAutoReenable = lock.getBoolean("auto-reenable", true);
        }
    }

    public String serverId() { return serverId; }
    public boolean sqlite() { return !"mysql".equalsIgnoreCase(storageType); }
    public String sqliteFile() { return sqliteFile; }
    public String tablePrefix() { return tablePrefix; }
    public String mysqlHost() { return mysqlHost; }
    public int mysqlPort() { return mysqlPort; }
    public String mysqlDatabase() { return mysqlDatabase; }
    public String mysqlUser() { return mysqlUser; }
    public String mysqlPassword() { return mysqlPassword; }
    public String formatPrefix() { return formatPrefix; }
    public String formatName() { return formatName; }
    public String formatMessage() { return formatMessage; }
    public String hoverPrefix() { return hoverPrefix; }
    public String hoverName() { return hoverName; }
    public String hoverMessage() { return hoverMessage; }
    public boolean joinLeaveEnabled() { return joinLeaveEnabled; }
    public boolean welcomeEnabled() { return welcomeEnabled; }
    public boolean welcomeFixed() { return welcomeFixed; }
    public int welcomeDelayTicks() { return welcomeDelayTicks; }
    public List<String> welcomeLines() { return welcomeLines; }
    public boolean scheduledEnabled() { return scheduledEnabled; }
    public boolean scheduledFixed() { return scheduledFixed; }
    public boolean scheduledLogConsole() { return scheduledLogConsole; }
    public String scheduledManualPrefix() { return scheduledManualPrefix; }
    public List<ScheduledMessage> scheduledMessages() { return scheduledMessages; }
    public List<ScheduledGroup> scheduledGroups() { return scheduledGroups; }
    public ChatGroup group(org.bukkit.entity.Player player) {
        ChatGroup fallback = new ChatGroup("player", "普通玩家", "", List.of());
        // Explicit assignments take precedence over inherited permissions.
        for (ChatGroup group : chatGroups) {
            if (group.players().stream().anyMatch(name -> name.equalsIgnoreCase(player.getName())
                    || name.equalsIgnoreCase(player.getUniqueId().toString()))) return group;
        }
        for (ChatGroup group : chatGroups) {
            if (group.permission().isBlank() && group.players().isEmpty()) {
                fallback = group;
                continue;
            }
            if (!group.permission().isBlank() && player.hasPermission(group.permission())) {
                return group;
            }
        }
        return fallback;
    }

    public record ChatGroup(String id, String display, String permission, List<String> players) {}

    public List<String> forcedChannelIds() { return forcedChannelIds; }
    public boolean isForcedChannel(String id) {
        return id != null && forcedChannelIds.contains(id.toLowerCase(Locale.ROOT));
    }

    public static ScheduledMessage parseScheduledMessagePublic(Map<?, ?> map) {
        return parseScheduledMessage(map);
    }

    public static TitleRule parseTitleRulePublic(Map<?, ?> map) {
        return parseTitleRule(map);
    }

    private static TitleRule parseTitleRule(Map<?, ?> map) {
        if (map == null) return null;
        Object type = map.get("type");
        Object title = map.get("title");
        if (type == null || title == null) return null;
        Object id = map.get("id");
        Object th = map.get("threshold");
        Object perm = map.get("permission");
        Object msg = map.get("message");
        int threshold;
        try {
            threshold = th instanceof Number n ? n.intValue()
                    : (th == null ? 0 : Integer.parseInt(String.valueOf(th).trim()));
        } catch (NumberFormatException ex) {
            threshold = 0;
        }
        return new TitleRule(
                id == null || String.valueOf(id).isBlank() ? String.valueOf(type) : String.valueOf(id),
                String.valueOf(type),
                String.valueOf(title).toLowerCase(Locale.ROOT),
                Math.max(0, threshold),
                perm == null ? "" : String.valueOf(perm),
                msg == null ? "" : String.valueOf(msg)
        );
    }

    private static ScheduledMessage parseScheduledMessage(Map<?, ?> map) {
        Object id = map.get("id");
        Object interval = map.get("interval-seconds");
        Object linesObj = map.get("lines");
        List<String> lines = new ArrayList<>();
        if (linesObj instanceof List<?> list) {
            for (Object o : list) {
                if (o != null) lines.add(String.valueOf(o));
            }
        } else if (map.get("text") != null) {
            lines.add(String.valueOf(map.get("text")));
        }
        if (lines.isEmpty()) return null;
        int iv = interval instanceof Number n ? n.intValue() : 300;
        Object delay = map.get("delay-seconds");
        int dv = delay instanceof Number n ? n.intValue() : 30;
        Object random = map.get("random");
        boolean rnd = random instanceof Boolean b && b;
        String display = map.get("display") == null ? "chat" : String.valueOf(map.get("display"));
        return new ScheduledMessage(
                id == null ? "msg" : String.valueOf(id),
                Math.max(10, iv),
                Math.max(0, dv),
                map.get("channel") == null ? "" : String.valueOf(map.get("channel")),
                map.get("permission") == null ? "" : String.valueOf(map.get("permission")),
                rnd,
                map.get("prefix") == null ? "" : String.valueOf(map.get("prefix")),
                lines,
                display
        );
    }
    public String joinFormat() { return joinFormat; }
    public String quitFormat() { return quitFormat; }
    public Map<String, ChannelDef> channels() { return Collections.unmodifiableMap(channels); }
    public Map<String, MegaphoneDef> megaphones() { return Collections.unmodifiableMap(megaphones); }
    public Map<String, TitleDef> builtinTitles() { return Collections.unmodifiableMap(builtinTitles); }
    public Map<String, CrossCommandDef> crossCommands() { return Collections.unmodifiableMap(crossCommands); }
    public Map<String, String> emotes() { return Collections.unmodifiableMap(emotes); }
    public List<LevelRank> levelRanks() { return Collections.unmodifiableList(levelRanks); }
    public boolean titleRulesEnabled() { return titleRulesEnabled; }
    public boolean titleRulesNotify() { return titleRulesNotify; }
    public boolean titleRulesFixed() { return titleRulesFixed; }
    public List<TitleRule> titleRules() { return Collections.unmodifiableList(titleRules); }
    public int maxEquippedTitles() { return maxEquippedTitles; }
    public List<String> titlePriority() { return Collections.unmodifiableList(titlePriority); }
    public List<String> filterWords() { return Collections.unmodifiableList(filterWords); }
    public boolean filterEnabled() { return filterEnabled && featureFilter; }
    public String filterAction() { return filterAction; }
    public String filterReplacement() { return filterReplacement; }
    public boolean filterOpStrict() { return filterOpStrict; }
    public void setFilterOpStrict(boolean value) { this.filterOpStrict = value; }
    public boolean filterViolationsEnabled() { return filterViolationsEnabled; }
    public int filterViolationThreshold() { return filterViolationThreshold; }
    public int filterViolationWindowSeconds() { return filterViolationWindowSeconds; }
    public String filterViolationCommand() { return filterViolationCommand; }
    public boolean filterViolationResetOnPunish() { return filterViolationResetOnPunish; }
    public boolean filterViolationNotify() { return filterViolationNotify; }
    public boolean antiSpamEnabled() { return antiSpamEnabled; }
    public long antiSpamIntervalMs() { return antiSpamIntervalMs; }
    public int antiSpamMaxRepeat() { return antiSpamMaxRepeat; }
    public boolean antiSpamSimilar() { return antiSpamSimilar; }
    public boolean historyEnabled() { return historyEnabled; }
    public int historyKeep() { return historyKeep; }
    public int historyPerChannel() { return historyPerChannel; }
    public boolean pmEnabled() { return pmEnabled; }
    public boolean pmCrossServer() { return pmCrossServer && featureBridge; }
    public String pmFormat() { return pmFormat; }
    public String pmSpyFormat() { return pmSpyFormat; }
    public boolean reportEnabled() { return reportEnabled; }
    public String reportCommand() { return reportCommand; }
    public String reportCommandNoTarget() { return reportCommandNoTarget; }
    public int reportKeep() { return reportKeep; }
    public boolean mentionEnabled() { return mentionEnabled; }
    public String mentionSound() { return mentionSound; }
    public String mentionHighlight() { return mentionHighlight; }
    public String mentionDisplay() { return mentionDisplay; }
    public String mentionTitleFormat() { return mentionTitleFormat; }
    public String mentionSubtitleFormat() { return mentionSubtitleFormat; }
    public boolean itemShowEnabled() { return itemShowEnabled; }
    public String itemToken() { return itemToken; }
    public String itemFormat() { return itemFormat; }
    public boolean emotesEnabled() { return emotesEnabled; }
    public boolean nicknameEnabled() { return nicknameEnabled; }
    public int nicknameMax() { return nicknameMax; }
    public boolean nicknameMini() { return nicknameMini; }
    public String nicknamePerm() { return nicknamePerm; }
    public boolean luckpermsPrefix() { return luckpermsPrefix; }
    public boolean luckpermsSuffix() { return luckpermsSuffix; }
    public String papiPrefix() { return papiPrefix; }
    public String papiSuffix() { return papiSuffix; }
    public boolean economyEnabled() { return economyEnabled; }
    public boolean levelsEnabled() { return levelsEnabled; }
    public boolean spyRequiresConsole() { return spyRequiresConsole; }
    public int spySeconds() { return spySeconds; }
    public boolean muteChatRequiresConsole() { return muteChatRequiresConsole; }
    public boolean channelBanRequiresConsole() { return channelBanRequiresConsole; }
    public boolean redisEnabled() { return redisEnabled && featureBridge; }
    public String redisHost() { return redisHost; }
    public int redisPort() { return redisPort; }
    public String redisPassword() { return redisPassword; }
    public String redisChannel() { return redisChannel; }
    public boolean peersEnabled() { return peersEnabled && featureBridge; }
    public String peersKey() { return peersKey; }
    public boolean peersListen() { return peersListen; }
    public int peersPort() { return peersPort; }
    public List<Peer> peers() { return Collections.unmodifiableList(peers); }
    public List<String> crossCommandAllow() { return Collections.unmodifiableList(crossCommandAllow); }
    public boolean preferDialog() { return preferDialog; }
    public boolean featureMute() { return featureMute; }
    public boolean featureChannels() { return featureChannels; }
    public boolean featureMegaphones() { return featureMegaphones; }
    public boolean featureTitles() { return featureTitles; }
    public boolean featureFilter() { return featureFilter; }
    public boolean featureBridge() { return featureBridge; }
    public boolean securityLockEnabled() { return securityLockEnabled; }
    public int securityLockUnlockSeconds() { return securityLockUnlockSeconds; }
    public boolean securityLockAutoGenerate() { return securityLockAutoGenerate; }
    public boolean securityLockBlockCommands() { return securityLockBlockCommands; }
    public boolean securityLockAutoReenable() { return securityLockAutoReenable; }

    public record ChannelDef(String id, String display, String permission, boolean listenDefault, boolean crossServer,
                             String formatOverride, boolean isPrivate, String password) {}
    public record MegaphoneDef(String id, String display, String permission, int cooldown, double cost,
                               boolean crossServer, String format) {}
    public record TitleDef(String id, String display, String hover, String permission) {}
    public record CrossCommandDef(String id, String permission, String remote) {}
    public record Peer(String host, int port, String key) {}
    public record LevelRank(String id, int threshold, String titleId, String display) {}

    public record TitleRule(String id, String type, String titleId, int threshold,
                            String permission, String message) {}
    public record ScheduledMessage(String id, int intervalSeconds, int delaySeconds, String channel,
                                   String permission, boolean random, String prefix, List<String> lines,
                                   String display) {}

    public record ScheduledGroup(String id, int intervalSeconds, int delaySeconds, String mode,
                                 String channel, String permission, String prefix, List<String> messages,
                                 String display) {}
}
