package dev.rong.goodchat;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/** 把 jar 内默认配置的新键合并进已有 config.yml（不覆盖已有值）。 */
public final class ConfigUpgrader {
    public static final int CONFIG_VERSION = 9;

    private ConfigUpgrader() {
    }

    public static void upgrade(JavaPlugin plugin) {
        plugin.saveDefaultConfig();
        FileConfiguration cfg = plugin.getConfig();
        FileConfiguration def = loadDefault(plugin);
        if (def == null) {
            return;
        }
        boolean changed = mergeMissing(cfg, def, "");
        // 只强制保证 global 频道存在；trade/staff 不强制写入
        if (!cfg.isConfigurationSection("channels.global")) {
            cfg.set("channels.global.display", "<green>全局");
            cfg.set("channels.global.permission", "goodchat.channel.global");
            cfg.set("channels.global.listen-default", true);
            cfg.set("channels.global.cross-server", true);
            cfg.set("channels.global.private", false);
            cfg.set("channels.global.password", "");
            changed = true;
        }
        if (!cfg.isSet("welcome.fixed")) {
            cfg.set("welcome.fixed", false);
            changed = true;
        }
        if (!cfg.isSet("scheduled-messages.fixed")) {
            cfg.set("scheduled-messages.fixed", false);
            changed = true;
        }
        int ver = cfg.getInt("config-version", 0);
        // 1.1.7 误把 @ 提醒默认值写成 chat_title；1.1.8 恢复为 chat（用户自己改过的其它值不动）
        if (ver < 8 && "chat_title".equalsIgnoreCase(cfg.getString("mention.display", ""))) {
            cfg.set("mention.display", "chat");
            changed = true;
        }
        if (ver < 9 && cfg.isList("channels-forced")) {
            java.util.Set<String> forced = new java.util.LinkedHashSet<>();
            forced.add("force");
            for (String id : cfg.getStringList("channels-forced")) {
                if (!id.equalsIgnoreCase("global")) forced.add(id);
            }
            cfg.set("channels-forced", new java.util.ArrayList<>(forced));
            changed = true;
        }
        if (ver < CONFIG_VERSION) {
            cfg.set("config-version", CONFIG_VERSION);
            changed = true;
        }
        if (changed) {
            plugin.saveConfig();
            plugin.getLogger().info("已升级 config.yml（缺失项已补全，已有内容未覆盖）。version=" + CONFIG_VERSION);
        }
    }

    private static FileConfiguration loadDefault(JavaPlugin plugin) {
        try (InputStream in = plugin.getResource("config.yml")) {
            if (in == null) return null;
            return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (Exception e) {
            plugin.getLogger().warning("读取默认配置失败: " + e.getMessage());
            return null;
        }
    }

    private static boolean mergeMissing(FileConfiguration cfg, ConfigurationSection def, String path) {
        boolean changed = false;
        Set<String> keys = def.getKeys(false);
        for (String key : keys) {
            String full = path.isEmpty() ? key : path + "." + key;
            if (def.isConfigurationSection(key)) {
                ConfigurationSection child = def.getConfigurationSection(key);
                if (child == null) continue;
                if (!cfg.isConfigurationSection(full)) {
                    // 整段缺失才拷贝（channels 例外：只保证在外层处理 global）
                    if ("channels".equals(full)) {
                        if (!cfg.isConfigurationSection("channels")) {
                            cfg.createSection("channels");
                            changed = true;
                        }
                        ConfigurationSection ch = cfg.getConfigurationSection("channels");
                        ConfigurationSection dch = def.getConfigurationSection("channels");
                        if (ch != null && dch != null && !ch.isConfigurationSection("global") && dch.isConfigurationSection("global")) {
                            ch.createSection("global", dch.getConfigurationSection("global").getValues(true));
                            changed = true;
                        }
                        continue;
                    }
                    cfg.createSection(full, child.getValues(true));
                    changed = true;
                } else {
                    changed |= mergeMissing(cfg, child, full);
                }
            } else if (!cfg.isSet(full)) {
                cfg.set(full, def.get(key));
                changed = true;
            }
        }
        return changed;
    }
}
