package dev.rong.goodchat;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * OP 可改的欢迎文本 / 定时消息（runtime.yml）。
 * 当 config 里 fixed=true 时忽略本文件，只用配置文件。
 */
public final class RuntimeContent {
    private final GoodChatPlugin plugin;
    private final File file;
    private FileConfiguration yaml;
    private final List<String> welcomeLines = new ArrayList<>();
    private final List<Settings.ScheduledMessage> scheduledMessages = new ArrayList<>();
    private final List<Settings.TitleRule> titleRules = new ArrayList<>();
    private final List<Settings.TitleRule> folderTitleRules = new ArrayList<>();
    private final Set<String> disabledChannels = new HashSet<>();
    private boolean welcomeOverride;
    private boolean scheduledOverride;
    private boolean titleRulesOverride;

    public RuntimeContent(GoodChatPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "runtime.yml");
    }

    public void load() {
        welcomeLines.clear();
        scheduledMessages.clear();
        titleRules.clear();
        folderTitleRules.clear();
        disabledChannels.clear();
        welcomeOverride = false;
        scheduledOverride = false;
        titleRulesOverride = false;
        if (!file.exists()) {
            yaml = new YamlConfiguration();
            loadFolderTitleRules();
            return;
        }
        yaml = YamlConfiguration.loadConfiguration(file);
        if (yaml.isList("welcome.lines")) {
            welcomeOverride = true;
            welcomeLines.addAll(yaml.getStringList("welcome.lines"));
        }
        if (yaml.isList("scheduled.messages")) {
            scheduledOverride = true;
            for (Map<?, ?> map : yaml.getMapList("scheduled.messages")) {
                Settings.ScheduledMessage m = Settings.parseScheduledMessagePublic(map);
                if (m != null) scheduledMessages.add(m);
            }
        }
        if (yaml.isList("title-rules.rules")) {
            titleRulesOverride = true;
            for (Map<?, ?> map : yaml.getMapList("title-rules.rules")) {
                Settings.TitleRule rule = Settings.parseTitleRulePublic(map);
                if (rule != null) titleRules.add(rule);
            }
        }
        for (String id : yaml.getStringList("disabled-channels")) {
            if (id != null && !id.isBlank()) {
                disabledChannels.add(id.toLowerCase(Locale.ROOT));
            }
        }
        loadFolderTitleRules();
    }

    private void loadFolderTitleRules() {
        File folder = new File(plugin.getDataFolder(), "title-rules");
        if (!folder.exists() && !folder.mkdirs()) {
            plugin.getLogger().warning("无法创建 title-rules 配置文件夹");
            return;
        }
        File example = new File(folder, "example.yml.disabled");
        if (!example.exists()) {
            try {
                java.nio.file.Files.writeString(example.toPath(),
                        "# 改名为 example.yml 后启用；可在此文件追加多条规则。\n"
                                + "rules:\n  - id: level-30\n    type: level\n    threshold: 30\n    title: vip\n"
                                + "    message: \"<gold>达到 30 级，获得 VIP 头衔\"\n");
            } catch (java.io.IOException ex) {
                plugin.getLogger().warning("写入头衔条件示例失败: " + ex.getMessage());
            }
        }
        File[] files = folder.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".yml"));
        if (files == null) return;
        java.util.Arrays.sort(files, java.util.Comparator.comparing(File::getName));
        for (File ruleFile : files) {
            YamlConfiguration config = YamlConfiguration.loadConfiguration(ruleFile);
            for (Map<?, ?> row : config.getMapList("rules")) {
                Settings.TitleRule rule = Settings.parseTitleRulePublic(row);
                if (rule != null) folderTitleRules.add(rule);
                else plugin.getLogger().warning("无效头衔条件: " + ruleFile.getName());
            }
        }
    }

    public void save() {
        if (yaml == null) yaml = new YamlConfiguration();
        try {
            if (welcomeOverride) {
                yaml.set("welcome.lines", new ArrayList<>(welcomeLines));
            }
            if (scheduledOverride) {
                List<Map<String, Object>> list = new ArrayList<>();
                for (Settings.ScheduledMessage m : scheduledMessages) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", m.id());
                    row.put("interval-seconds", m.intervalSeconds());
                    row.put("delay-seconds", m.delaySeconds());
                    row.put("channel", m.channel());
                    row.put("permission", m.permission());
                    row.put("random", m.random());
                    row.put("prefix", m.prefix());
                    row.put("display", m.display() == null || m.display().isBlank() ? "chat" : m.display());
                    row.put("lines", new ArrayList<>(m.lines()));
                    list.add(row);
                }
                yaml.set("scheduled.messages", list);
            }
            yaml.set("disabled-channels", new ArrayList<>(disabledChannels));
            if (titleRulesOverride) {
                List<Map<String, Object>> list = new ArrayList<>();
                for (Settings.TitleRule rule : titleRules) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", rule.id());
                    row.put("type", rule.type());
                    row.put("title", rule.titleId());
                    row.put("threshold", rule.threshold());
                    row.put("permission", rule.permission() == null ? "" : rule.permission());
                    row.put("message", rule.message() == null ? "" : rule.message());
                    list.add(row);
                }
                yaml.set("title-rules.rules", list);
            }
            yaml.save(file);
        } catch (Exception e) {
            plugin.getLogger().warning("保存 runtime.yml 失败: " + e.getMessage());
        }
    }

    public boolean isListenDenied(String channel, java.util.UUID player) {
        return yaml.getStringList("channel-listen-denied." + channel).contains(player.toString());
    }

    public void setListenDenied(String channel, java.util.UUID player, boolean denied) {
        if (plugin.settings().isForcedChannel(channel)) {
            throw new IllegalArgumentException("不能禁止收听强制频道");
        }
        String path = "channel-listen-denied." + channel;
        Set<String> players = new java.util.LinkedHashSet<>(yaml.getStringList(path));
        if (denied) players.add(player.toString());
        else players.remove(player.toString());
        yaml.set(path, new ArrayList<>(players));
        save();
    }

    public boolean isChannelDisabled(String id) {
        return id != null && disabledChannels.contains(id.toLowerCase(Locale.ROOT));
    }

    public Set<String> disabledChannels() {
        return Set.copyOf(disabledChannels);
    }

    /** 禁用配置里的非强制频道（如 trade/staff），不是删库自定义频道。 */
    public void disableChannel(String id) {
        String key = id.toLowerCase(Locale.ROOT);
        if (plugin.settings().isForcedChannel(key)) {
            throw new IllegalStateException("强制频道不能删除: " + key);
        }
        disabledChannels.add(key);
        save();
    }

    public void enableChannel(String id) {
        disabledChannels.remove(id.toLowerCase(Locale.ROOT));
        save();
    }

    public List<String> effectiveWelcomeLines() {
        if (plugin.settings().welcomeFixed()) {
            return plugin.settings().welcomeLines();
        }
        if (welcomeOverride) return welcomeLines;
        return plugin.settings().welcomeLines();
    }

    public List<Settings.ScheduledMessage> effectiveScheduledMessages() {
        if (plugin.settings().scheduledFixed()) {
            return plugin.settings().scheduledMessages();
        }
        if (scheduledOverride) return scheduledMessages;
        return plugin.settings().scheduledMessages();
    }

    public boolean canEditWelcome() {
        return !plugin.settings().welcomeFixed();
    }

    public boolean canEditScheduled() {
        return !plugin.settings().scheduledFixed();
    }

    /** 头衔获取条件：界面改的优先（runtime.yml），config title-rules.fixed=true 时锁定为配置。 */
    public List<Settings.TitleRule> effectiveTitleRules() {
        List<Settings.TitleRule> all = new ArrayList<>(baseTitleRules());
        all.addAll(folderTitleRules);
        return List.copyOf(all);
    }

    private List<Settings.TitleRule> baseTitleRules() {
        if (plugin.settings().titleRulesFixed()) return plugin.settings().titleRules();
        return titleRulesOverride ? titleRules : plugin.settings().titleRules();
    }

    public boolean canEditTitleRules() {
        return !plugin.settings().titleRulesFixed();
    }

    public boolean isFolderTitleRule(String id) {
        return folderTitleRules.stream().anyMatch(rule -> rule.id().equalsIgnoreCase(id));
    }

    public void setTitleRules(List<Settings.TitleRule> rules) {
        if (!canEditTitleRules()) {
            throw new IllegalStateException("获取条件已在配置中锁定 (title-rules.fixed: true)");
        }
        titleRules.clear();
        if (rules != null) titleRules.addAll(rules);
        titleRulesOverride = true;
        save();
    }

    public void addTitleRule(Settings.TitleRule rule) {
        List<Settings.TitleRule> cur = new ArrayList<>(baseTitleRules());
        cur.removeIf(r -> r.id().equalsIgnoreCase(rule.id()));
        cur.add(rule);
        setTitleRules(cur);
    }

    public void removeTitleRule(String id) {
        List<Settings.TitleRule> cur = new ArrayList<>(baseTitleRules());
        cur.removeIf(r -> r.id().equalsIgnoreCase(id));
        setTitleRules(cur);
    }

    public void resetTitleRulesToConfig() {
        if (!canEditTitleRules()) {
            throw new IllegalStateException("获取条件已锁定");
        }
        titleRulesOverride = false;
        titleRules.clear();
        if (yaml != null) yaml.set("title-rules", null);
        save();
    }

    public void setWelcomeLines(List<String> lines) {
        if (!canEditWelcome()) throw new IllegalStateException("欢迎文本已在配置中锁定 (welcome.fixed: true)");
        welcomeLines.clear();
        if (lines != null) welcomeLines.addAll(lines);
        welcomeOverride = true;
        save();
    }

    public void addWelcomeLine(String line) {
        List<String> cur = new ArrayList<>(effectiveWelcomeLines());
        cur.add(line);
        setWelcomeLines(cur);
    }

    public void clearWelcome() {
        setWelcomeLines(List.of());
    }

    public void setScheduledMessages(List<Settings.ScheduledMessage> messages) {
        if (!canEditScheduled()) throw new IllegalStateException("定时消息已在配置中锁定 (scheduled-messages.fixed: true)");
        scheduledMessages.clear();
        if (messages != null) scheduledMessages.addAll(messages);
        scheduledOverride = true;
        save();
        if (plugin.scheduled() != null) plugin.scheduled().start();
    }

    public void addScheduledSimple(String id, int intervalSec, String line) {
        addScheduledSimple(id, intervalSec, line, "chat");
    }

    public void addScheduledSimple(String id, int intervalSec, String line, String display) {
        List<Settings.ScheduledMessage> cur = new ArrayList<>(effectiveScheduledMessages());
        cur.add(new Settings.ScheduledMessage(
                id == null || id.isBlank() ? "op-" + (cur.size() + 1) : id,
                Math.max(10, intervalSec),
                30,
                "",
                "",
                false,
                "<aqua>[提示] </aqua>",
                List.of(line),
                display == null || display.isBlank() ? "chat" : display
        ));
        setScheduledMessages(cur);
    }

    public void removeScheduled(String id) {
        List<Settings.ScheduledMessage> cur = new ArrayList<>(effectiveScheduledMessages());
        cur.removeIf(m -> m.id().equalsIgnoreCase(id));
        setScheduledMessages(cur);
    }

    public void resetWelcomeToConfig() {
        if (!canEditWelcome()) throw new IllegalStateException("欢迎文本已锁定");
        welcomeOverride = false;
        welcomeLines.clear();
        if (yaml != null) yaml.set("welcome", null);
        save();
    }

    public void resetScheduledToConfig() {
        if (!canEditScheduled()) throw new IllegalStateException("定时消息已锁定");
        scheduledOverride = false;
        scheduledMessages.clear();
        if (yaml != null) yaml.set("scheduled", null);
        save();
        if (plugin.scheduled() != null) plugin.scheduled().start();
    }
}
