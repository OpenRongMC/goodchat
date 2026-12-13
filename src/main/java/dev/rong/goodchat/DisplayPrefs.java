package dev.rong.goodchat;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 玩家个人显示偏好（如 @提醒用 /title）。 */
public final class DisplayPrefs {
    private final GoodChatPlugin plugin;
    private final Map<UUID, ScreenDisplay.Mode> mentionDisplay = new ConcurrentHashMap<>();
    private File file;
    private YamlConfiguration yaml;

    public DisplayPrefs(GoodChatPlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        mentionDisplay.clear();
        file = new File(plugin.getDataFolder(), "display-prefs.yml");
        yaml = file.exists() ? YamlConfiguration.loadConfiguration(file) : new YamlConfiguration();
        if (yaml.isConfigurationSection("mention")) {
            for (String key : yaml.getConfigurationSection("mention").getKeys(false)) {
                try {
                    UUID id = UUID.fromString(key);
                    mentionDisplay.put(id, ScreenDisplay.Mode.parse(yaml.getString("mention." + key)));
                } catch (Exception ignored) {
                }
            }
        }
    }

    public void save() {
        if (yaml == null) yaml = new YamlConfiguration();
        yaml.set("mention", null);
        for (Map.Entry<UUID, ScreenDisplay.Mode> e : mentionDisplay.entrySet()) {
            yaml.set("mention." + e.getKey(), e.getValue().name().toLowerCase(Locale.ROOT));
        }
        try {
            if (file == null) file = new File(plugin.getDataFolder(), "display-prefs.yml");
            yaml.save(file);
        } catch (Exception ex) {
            plugin.getLogger().warning("保存 display-prefs.yml 失败: " + ex.getMessage());
        }
    }

    String nicknameMode(Player player, String context) {
        return yaml.getString("nickname." + player.getUniqueId() + "." + context);
    }

    void setNicknameMode(Player player, String context, String mode) {
        yaml.set("nickname." + player.getUniqueId() + "." + context, mode);
        save();
    }

    public ScreenDisplay.Mode mentionMode(Player player) {
        ScreenDisplay.Mode override = mentionDisplay.get(player.getUniqueId());
        if (override != null) return override;
        return ScreenDisplay.Mode.parse(plugin.settings().mentionDisplay());
    }

    public void setMentionMode(Player player, ScreenDisplay.Mode mode) {
        if (mode == null) {
            mentionDisplay.remove(player.getUniqueId());
        } else {
            mentionDisplay.put(player.getUniqueId(), mode);
        }
        save();
    }
}
