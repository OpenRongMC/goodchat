package dev.rong.goodchat;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.server.ServerCommandEvent;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.security.SecureRandom;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;

/**
 * GoodChat 安全锁（放宽版）：
 * - 控制台/后台：可直接 disable，不要求 unlock
 * - OP/玩家：需后台开关开 + /gchat unlock &lt;token&gt;；非法尝试一律拦截并上报后台
 */
public final class SecurityLock implements Listener {
    private static final Pattern DANGER = Pattern.compile(
            "(?i).*(?:plugman|plugmanx|pluginmanager|\\bpm\\b)\\s+(?:disable|unload|destory|destroy|delete)\\b.*\\bgoodchat\\b.*"
    );
    private static final Pattern DANGER_ALT = Pattern.compile(
            "(?i).*(?:disable|unload)\\s+plugin\\s+goodchat\\b.*"
    );
    private static final String TOKEN_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789abcdefghijkmnopqrstuvwxyz";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final GoodChatPlugin plugin;
    private final AtomicLong unlockUntil = new AtomicLong(0);
    private final AtomicBoolean backendSwitchOn = new AtomicBoolean(false);
    private final AtomicBoolean consoleAuthorized = new AtomicBoolean(false);
    private final AtomicInteger opWarnCount = new AtomicInteger(0);
    private final File stateFile;
    private volatile String unlockToken = "";
    private volatile String backendToken = "";
    private volatile boolean serverStopping;

    public SecurityLock(GoodChatPlugin plugin) {
        this.plugin = plugin;
        this.stateFile = new File(plugin.getDataFolder(), "security-lock.yml");
        loadState();
        bootTokens();
    }

    public void loadState() {
        if (!stateFile.exists()) {
            backendSwitchOn.set(false);
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(stateFile);
        backendSwitchOn.set(yaml.getBoolean("backend-switch", false));
        String u = yaml.getString("unlock-token", "");
        String b = yaml.getString("backend-token", "");
        if (u != null && !u.isBlank()) {
            unlockToken = u;
        }
        if (b != null && !b.isBlank()) {
            backendToken = b;
        }
        opWarnCount.set(Math.max(0, yaml.getInt("op-warn-count", 0)));
    }

    public void bootTokens() {
        if (!plugin.settings().securityLockEnabled()) {
            return;
        }
        if (plugin.settings().securityLockAutoGenerate()
                || unlockToken.isBlank() || backendToken.isBlank()) {
            unlockToken = randomToken(16);
            backendToken = randomToken(16);
            while (backendToken.equals(unlockToken)) {
                backendToken = randomToken(16);
            }
        }
        saveState();
        plugin.getLogger().warning("========== GoodChat 安全锁口令（本次启动） ==========");
        plugin.getLogger().warning("后台开关口令 (backend): " + backendToken);
        plugin.getLogger().warning("  /gchat security backend on|off <backend>");
        plugin.getLogger().warning("临时解锁口令 (unlock):  " + unlockToken);
        plugin.getLogger().warning("  OP 禁用前: /gchat unlock <unlock>（仅控制台执行）");
        plugin.getLogger().warning("控制台可直接 disable；OP 需 unlock；OP 非法尝试会被拦截并上报后台。");
        plugin.getLogger().warning("====================================================");
    }

    private void saveState() {
        try {
            File parent = stateFile.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.set("backend-switch", backendSwitchOn.get());
            yaml.set("unlock-token", unlockToken);
            yaml.set("backend-token", backendToken);
            yaml.set("op-warn-count", opWarnCount.get());
            yaml.save(stateFile);
        } catch (Exception exception) {
            plugin.getLogger().warning("写入 security-lock.yml 失败: " + exception.getMessage());
        }
    }

    private static String randomToken(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(TOKEN_ALPHABET.charAt(RANDOM.nextInt(TOKEN_ALPHABET.length())));
        }
        return sb.toString();
    }

    public boolean backendCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof ConsoleCommandSender)) {
            sender.sendMessage(Texts.style("<red>后台开关仅允许控制台"));
            return true;
        }
        if (!plugin.settings().securityLockEnabled()) {
            sender.sendMessage(Texts.style("<yellow>features.security-lock 未开启"));
            return true;
        }
        if (args.length < 2) {
            sender.sendMessage(Texts.style("<gray>用法: /gchat security backend on|off <backend-token>"));
            return true;
        }
        if (!args[1].equals(backendToken)) {
            sender.sendMessage(Texts.style("<red>后台口令错误"));
            return true;
        }
        String mode = args[0].toLowerCase(Locale.ROOT);
        if (mode.equals("off") || mode.equals("关")) {
            backendSwitchOn.set(false);
            unlockUntil.set(0);
            saveState();
            sender.sendMessage(Texts.style("<green>后台开关已关：OP 侧禁止 disable（控制台仍可直接关）"));
            return true;
        }
        if (mode.equals("on") || mode.equals("开")) {
            backendSwitchOn.set(true);
            saveState();
            sender.sendMessage(Texts.style("<yellow>后台开关已开：请再 /gchat unlock <token> 后 OP 才可短时 disable"));
            return true;
        }
        sender.sendMessage(Texts.style("<gray>用法: /gchat security backend on|off <backend-token>"));
        return true;
    }

    public boolean unlock(CommandSender sender, String[] args) {
        if (!(sender instanceof ConsoleCommandSender)) {
            sender.sendMessage(Texts.style("<red>unlock 仅允许控制台"));
            return true;
        }
        if (!plugin.settings().securityLockEnabled()) {
            sender.sendMessage(Texts.style("<yellow>features.security-lock 未开启"));
            return true;
        }
        if (!backendSwitchOn.get()) {
            sender.sendMessage(Texts.style("<red>后台开关是关的。先 /gchat security backend on <backend-token>"));
            return true;
        }
        if (args.length < 1 || !args[0].equals(unlockToken)) {
            sender.sendMessage(Texts.style("<red>用法: /gchat unlock <token>"));
            return true;
        }
        unlockUntil.set(System.currentTimeMillis() + plugin.settings().securityLockUnlockSeconds() * 1000L);
        opWarnCount.set(0);
        saveState();
        sender.sendMessage(Texts.style("<green>已临时解锁 <white>"
                + plugin.settings().securityLockUnlockSeconds() + "s <green>（OP 可 disable）"));
        return true;
    }

    public boolean status(CommandSender sender) {
        sender.sendMessage(Texts.style("<gold>GoodChat 安全锁"));
        sender.sendMessage(Texts.style("<gray>功能: <white>" + (plugin.settings().securityLockEnabled() ? "开" : "关")));
        sender.sendMessage(Texts.style("<gray>后台开关: <white>" + (backendSwitchOn.get() ? "开" : "关")));
        long left = unlockUntil.get() - System.currentTimeMillis();
        sender.sendMessage(Texts.style("<gray>OP 临时解锁: <white>" + (left > 0 ? (left / 1000) + "s" : "无")));
        sender.sendMessage(Texts.style("<gray>控制台: <white>可直接 disable"));
        sender.sendMessage(Texts.style("<gray>非授权拦截次数: <white>" + opWarnCount.get()));
        if (sender instanceof ConsoleCommandSender) {
            sender.sendMessage(Texts.style("<gray>backend: <white>" + backendToken));
            sender.sendMessage(Texts.style("<gray>unlock:  <white>" + unlockToken));
        }
        return true;
    }

    /** 控制台永远允许；OP 需开关开 + unlock 窗口。 */
    public boolean allowDisableNow(CommandSender sender) {
        if (!plugin.settings().securityLockEnabled()) {
            return true;
        }
        if (serverStopping || isServerStopping()) {
            return true;
        }
        if (sender instanceof ConsoleCommandSender) {
            return true;
        }
        if (!backendSwitchOn.get()) {
            return false;
        }
        return System.currentTimeMillis() <= unlockUntil.get();
    }

    public void markStopping() {
        serverStopping = true;
    }

    private static boolean isServerStopping() {
        try {
            return Bukkit.isStopping();
        } catch (Throwable ignored) {
            return false;
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPlayerCommand(PlayerCommandPreprocessEvent event) {
        if (!plugin.settings().securityLockEnabled() || !plugin.settings().securityLockBlockCommands()) {
            return;
        }
        if (!isDanger(event.getMessage())) {
            return;
        }
        if (allowDisableNow(event.getPlayer())) {
            return;
        }
        event.setCancelled(true);
        int n = opWarnCount.incrementAndGet();
        saveState();
        // 不向执行者透露“可反复/第几次”，避免鼓励继续尝试；次数只给后台看
        event.getPlayer().sendMessage(Texts.style("<red>GoodChat：未授权操作已被拦截，后台已收到记录。"));
        if (n % 3 == 0) {
            alert("OP " + event.getPlayer().getName() + " 连续尝试禁用 GoodChat（已拦截 " + n + " 次）: "
                    + event.getMessage() + " — 建议核查该 OP 的权限");
        } else {
            alert("OP " + event.getPlayer().getName() + " 试图禁用 GoodChat（已拦截）: " + event.getMessage());
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onServerCommand(ServerCommandEvent event) {
        String cmd = event.getCommand();
        if (cmd == null) {
            return;
        }
        String lower = cmd.toLowerCase(Locale.ROOT).trim();
        if (lower.equals("stop") || lower.startsWith("stop ")
                || lower.equals("restart") || lower.startsWith("restart ")) {
            markStopping();
            return;
        }
        if (!plugin.settings().securityLockEnabled() || !plugin.settings().securityLockBlockCommands()) {
            return;
        }
        if (!(isDanger("/" + cmd) || isDanger(cmd))) {
            return;
        }
        // 控制台：直接放行，并标记授权以免 auto-reenable
        if (event.getSender() instanceof ConsoleCommandSender) {
            consoleAuthorized.set(true);
            FoliaTasks.runGlobalDelayed(plugin, () -> consoleAuthorized.set(false), 40L);
            return;
        }
        if (allowDisableNow(event.getSender())) {
            return;
        }
        event.setCancelled(true);
        int n = opWarnCount.incrementAndGet();
        saveState();
        event.getSender().sendMessage(Texts.style("<red>未授权操作已被拦截，后台已收到记录。"));
        alert("控制台之外的 " + event.getSender().getName() + " 试图执行危险指令（已拦截 " + n + " 次）: " + cmd);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPluginDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin || !plugin.settings().securityLockEnabled()) {
            return;
        }
        if (serverStopping || isServerStopping() || consoleAuthorized.get()) {
            return;
        }
        if (System.currentTimeMillis() <= unlockUntil.get() && backendSwitchOn.get()) {
            return;
        }
        if (!plugin.settings().securityLockAutoReenable()) {
            alert("GoodChat 被非授权禁用（auto-reenable=false）");
            return;
        }
        alert("非授权禁用（OP 未 unlock），正在重开…");
        Plugin host = findHost();
        Runnable reenable = () -> {
            try {
                Bukkit.getPluginManager().enablePlugin(plugin);
                alert("GoodChat 已自动重新启用");
            } catch (Throwable failure) {
                Bukkit.getLogger().severe("[GoodChat 安全锁] 重开失败: " + failure.getMessage());
            }
        };
        if (host != null) {
            FoliaTasks.runGlobalDelayed(host, reenable, 5L);
        }
    }

    private Plugin findHost() {
        for (Plugin other : Bukkit.getPluginManager().getPlugins()) {
            if (other != plugin && other.isEnabled()) {
                return other;
            }
        }
        return null;
    }

    private static boolean isDanger(String raw) {
        if (raw == null || raw.isBlank()) {
            return false;
        }
        String text = raw.startsWith("/") ? raw.substring(1) : raw;
        return DANGER.matcher(text).matches() || DANGER_ALT.matcher(text).matches();
    }

    private void alert(String message) {
        plugin.getLogger().warning("[安全锁] " + message);
        String line = "<red>[GoodChat 安全锁] <white>" + message;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.isOp() || Perms.has(player, "goodchat.admin")) {
                player.sendMessage(Texts.style(line));
            }
        }
    }
}
