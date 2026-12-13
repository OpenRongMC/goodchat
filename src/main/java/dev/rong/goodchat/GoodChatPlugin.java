package dev.rong.goodchat;

import dev.rong.goodchat.bridge.BridgeBus;
import dev.rong.goodchat.qq.QqBridge;
import dev.rong.goodchat.qq.GroupBridgeAdapter;
import dev.rong.goodchat.command.ChannelCommand;
import dev.rong.goodchat.command.ChatCommand;
import dev.rong.goodchat.command.FriendCommand;
import dev.rong.goodchat.command.MailCommand;
import dev.rong.goodchat.command.MsgCommand;
import dev.rong.goodchat.command.ShoutCommand;
import dev.rong.goodchat.storage.Storage;
import dev.rong.goodchat.storage.StorageFactory;
import dev.rong.goodchat.ui.ChestMenus;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class GoodChatPlugin extends JavaPlugin {
    private dev.rong.backup.BackupService backupService;
    private static GoodChatPlugin instance;

    private Settings settings;
    private Storage storage;
    private ChannelService channels;
    private MuteService mutes;
    private WordFilter wordFilter;
    private FilterViolations violations;
    private MentionService mentions;
    private ItemHover itemHover;
    private FormatEngine formatEngine;
    private TitleService titles;
    private OverheadTitles overheadTitles;
    private MegaphoneRegistry megaphones;
    private ChatPipeline pipeline;
    private BridgeBus bridge;
    private SecurityLock securityLock;
    private AntiSpam antiSpam;
    private EmoteService emotes;
    private NicknameService nicknames;
    private LevelService levels;
    private EconomyHook economy;
    private PrivateMessageService pms;
    private ReportService reports;
    private ScheduledMessageService scheduled;
    private RuntimeContent runtime;
    private TitleRuleService titleRules;
    private TitleBuffService titleBuffs;
    private TitleParticles titleParticles;
    private DisplayPrefs displayPrefs;
    private ProfileService profiles;
    private TitleShop titleShop;
    private QqBridge qqBridge;
    private final java.util.Map<String, GroupBridgeAdapter> groupBridgeAdapters = new java.util.LinkedHashMap<>();

    public static GoodChatPlugin get() {
        return instance;
    }

    @Override
    public void onEnable() {
        instance = this;
        ConfigUpgrader.upgrade(this);
        reloadConfig();
        settings = new Settings();
        settings.read(getConfig());
        Lang.get().load(this, getConfig());
        runtime = new RuntimeContent(this);
        runtime.load();
        displayPrefs = new DisplayPrefs(this);
        displayPrefs.load();
        profiles = new ProfileService(this);

        storage = StorageFactory.create(this);
        try {
            storage.open();
        } catch (Exception exception) {
            getLogger().severe("存储启动失败: " + exception.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        channels = new ChannelService(this);
        mutes = new MuteService(this);
        wordFilter = new WordFilter(this);
        violations = new FilterViolations(this);
        mentions = new MentionService(this);
        itemHover = new ItemHover(this);
        formatEngine = new FormatEngine(this);
        titles = new TitleService(this);
        overheadTitles = new OverheadTitles(this);
        megaphones = new MegaphoneRegistry(this);
        pipeline = new ChatPipeline(this);
        antiSpam = new AntiSpam(this);
        emotes = new EmoteService(this);
        nicknames = new NicknameService(this);
        levels = new LevelService(this);
        titleRules = new TitleRuleService(this);
        titleBuffs = new TitleBuffService(this);
        titleParticles = new TitleParticles(this);
        economy = new EconomyHook(this);
        titleShop = new TitleShop(this);
        pms = new PrivateMessageService(this);
        reports = new ReportService(this);
        scheduled = new ScheduledMessageService(this);

        for (Player player : Bukkit.getOnlinePlayers()) {
            PlayerMode.loadPref(player.getUniqueId(), storage.isComplexMode(player.getUniqueId()));
            if (storage.isUiChest(player.getUniqueId())) {
                UiMode.loadPref(player.getUniqueId(), "chest");
            }
        }

        if (settings.securityLockEnabled()) {
            securityLock = new SecurityLock(this);
            Bukkit.getPluginManager().registerEvents(securityLock, this);
        }

        Bukkit.getPluginManager().registerEvents(pipeline, this);
        Bukkit.getPluginManager().registerEvents(new ChestMenus(), this);
        Bukkit.getPluginManager().registerEvents(new dev.rong.goodchat.ui.TitleWarehouseMenu(this), this);
        dev.rong.goodchat.ui.TitleShopMenu titleShopMenu = new dev.rong.goodchat.ui.TitleShopMenu(this);
        Bukkit.getPluginManager().registerEvents(titleShopMenu, this);
        Bukkit.getPluginManager().registerEvents(new TitleCardService(this), this);
        Bukkit.getPluginManager().registerEvents(new CrossCommands(this), this);
        Bukkit.getPluginManager().registerEvents(new JoinLeaveListener(this), this);

        ChatCommand chat = new ChatCommand(this);
        if (getCommand("goodchat") != null) {
            getCommand("goodchat").setExecutor(chat);
            getCommand("goodchat").setTabCompleter(chat);
        }
        ChannelCommand ch = new ChannelCommand(this);
        if (getCommand("channel") != null) {
            getCommand("channel").setExecutor(ch);
            getCommand("channel").setTabCompleter(ch);
        }
        ShoutCommand shout = new ShoutCommand(this);
        if (getCommand("shout") != null) {
            getCommand("shout").setExecutor(shout);
            getCommand("shout").setTabCompleter(shout);
        }
        MsgCommand msg = new MsgCommand(this);
        if (getCommand("msg") != null) {
            getCommand("msg").setExecutor(msg);
            getCommand("msg").setTabCompleter(msg);
        }
        if (getCommand("r") != null) {
            getCommand("r").setExecutor(msg);
            getCommand("r").setTabCompleter(msg);
        }
        if (getCommand("reply") != null) {
            getCommand("reply").setExecutor(msg);
            getCommand("reply").setTabCompleter(msg);
        }
        if (getCommand("friend") != null) getCommand("friend").setExecutor(new FriendCommand(this));
        if (getCommand("mail") != null) getCommand("mail").setExecutor(new MailCommand(this));
        if (getCommand("gquick") != null) {
            var quick = new dev.rong.goodchat.command.QuickCommand(this);
            getCommand("gquick").setExecutor(quick);
            getCommand("gquick").setTabCompleter(quick);
        }
        if (getCommand("titleshop") != null) {
            var command = new dev.rong.goodchat.command.TitleShopCommand(this, titleShopMenu);
            getCommand("titleshop").setExecutor(command);
            getCommand("titleshop").setTabCompleter(command);
        }
        if (getCommand("titlecoin") != null) {
            var command = new dev.rong.goodchat.command.TitleCoinCommand(this);
            getCommand("titlecoin").setExecutor(command);
            getCommand("titlecoin").setTabCompleter(command);
        }

        bridge = new BridgeBus(this);
        bridge.start();
        qqBridge = new QqBridge(this);
        groupBridgeAdapters.values().forEach(qqBridge::registerAdapter);
        qqBridge.start();
        backupService = new dev.rong.backup.BackupService(this);
        backupService.start();
        Placeholders.register(this);
        scheduled.start();
        titleRules.start();
        titleBuffs.start();
        titleParticles.start();
        overheadTitles.start();

        getLogger().info("GoodChat " + getDescription().getVersion() + " 已启用 — 爱玩电脑的小融融 (ycrrongos)");
        getLogger().info("存储: " + (settings.sqlite() ? "SQLite" : "MySQL")
                + " | Bridge: " + bridge.statusLine()
                + " | 安全锁: " + (securityLock != null ? "开(放宽)" : "关")
                + " | 定时消息: " + (settings.scheduledEnabled() ? "开" : "关")
                + " | 欢迎锁定: " + (settings.welcomeFixed() ? "是" : "否"));
    }

    @Override
    public void onDisable() {
        if (backupService != null) backupService.stop();
        if (overheadTitles != null) overheadTitles.stop();
        if (titleRules != null) titleRules.stop();
        if (titleBuffs != null) titleBuffs.stop();
        if (titleParticles != null) titleParticles.stop();
        if (scheduled != null) scheduled.stop();
        if (securityLock != null) securityLock.markStopping();
        if (bridge != null) bridge.stop();
        if (qqBridge != null) qqBridge.stop();
        if (storage != null) storage.close();
        instance = null;
    }

    public void reloadAll() {
        ConfigUpgrader.upgrade(this);
        reloadConfig();
        if (backupService != null) backupService.start();
        settings.read(getConfig());
        Lang.get().load(this, getConfig());
        if (runtime == null) runtime = new RuntimeContent(this);
        runtime.load();
        if (displayPrefs == null) displayPrefs = new DisplayPrefs(this);
        displayPrefs.load();
        economy = new EconomyHook(this);
        if (overheadTitles != null) overheadTitles.start();
        if (scheduled != null) {
            scheduled.start();
        }
        if (titleRules != null) {
            titleRules.start();
        }
        if (titleBuffs != null) titleBuffs.start();
        if (titleParticles != null) titleParticles.start();
        if (bridge != null) {
            bridge.restart();
            getLogger().info("Bridge 已按配置重启: " + bridge.statusLine());
        }
        if (qqBridge != null) qqBridge.stop();
        qqBridge = new QqBridge(this);
        groupBridgeAdapters.values().forEach(qqBridge::registerAdapter);
        qqBridge.start();
    }

    public Settings settings() { return settings; }
    public Storage storage() { return storage; }
    public ChannelService channels() { return channels; }
    public MuteService mutes() { return mutes; }
    public WordFilter wordFilter() { return wordFilter; }
    public FilterViolations violations() { return violations; }
    public MentionService mentions() { return mentions; }
    public ItemHover itemHover() { return itemHover; }
    public FormatEngine formatEngine() { return formatEngine; }
    public TitleService titles() { return titles; }
    public void refreshOverheadTitles() { if (overheadTitles != null) overheadTitles.refreshNow(); }
    public MegaphoneRegistry megaphones() { return megaphones; }
    public ChatPipeline pipeline() { return pipeline; }
    public BridgeBus bridge() { return bridge; }
    public QqBridge qqBridge() { return qqBridge; }
    public void registerGroupBridgeAdapter(GroupBridgeAdapter adapter) {
        groupBridgeAdapters.put(adapter.id().toLowerCase(java.util.Locale.ROOT), adapter);
        if (qqBridge != null) qqBridge.registerAdapter(adapter);
    }
    public SecurityLock securityLock() { return securityLock; }
    public AntiSpam antiSpam() { return antiSpam; }
    public EmoteService emotes() { return emotes; }
    public NicknameService nicknames() { return nicknames; }
    public LevelService levels() { return levels; }
    public EconomyHook economy() { return economy; }
    public PrivateMessageService pms() { return pms; }
    public ReportService reports() { return reports; }
    public ScheduledMessageService scheduled() { return scheduled; }
    public RuntimeContent runtime() { return runtime; }
    public TitleRuleService titleRules() { return titleRules; }
    public DisplayPrefs displayPrefs() { return displayPrefs; }
    public ProfileService profiles() { return profiles; }
    public TitleShop titleShop() { return titleShop; }
}
