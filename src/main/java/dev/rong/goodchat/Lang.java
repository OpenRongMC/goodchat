package dev.rong.goodchat;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

public final class Lang {
    private static final Lang INSTANCE = new Lang();
    private final Map<String, String> messages = new LinkedHashMap<>();
    private String language = "zh_CN";

    public static Lang get() {
        return INSTANCE;
    }

    public void load(JavaPlugin plugin, FileConfiguration config) {
        messages.clear();
        language = config.getString("language", "zh_CN");
        if (language == null || language.isBlank()) {
            language = "zh_CN";
        }
        saveDefault(plugin, "lang/zh_CN.yml");
        saveDefault(plugin, "lang/en_US.yml");
        YamlConfiguration defaults = bundled(plugin, "lang/" + language + ".yml");
        if (defaults.getKeys(true).isEmpty()) {
            defaults = bundled(plugin, "lang/zh_CN.yml");
            language = "zh_CN";
        }
        File file = new File(plugin.getDataFolder(), "lang/" + language + ".yml");
        YamlConfiguration local = file.exists() ? YamlConfiguration.loadConfiguration(file) : new YamlConfiguration();
        for (String key : defaults.getKeys(true)) {
            if (defaults.isConfigurationSection(key)) {
                continue;
            }
            Object value = local.contains(key) ? local.get(key) : defaults.get(key);
            messages.put(key, String.valueOf(value));
        }
        for (String key : local.getKeys(true)) {
            if (!local.isConfigurationSection(key) && !messages.containsKey(key)) {
                messages.put(key, String.valueOf(local.get(key)));
            }
        }
    }

    public String language() {
        return language;
    }

    public String raw(String key, String fallback) {
        String value = messages.get(key);
        return value == null || value.isBlank() ? fallback : value;
    }

    public String get(String key, String fallback, Object... args) {
        String text = raw(key, fallback);
        for (int index = 0; index < args.length; index++) {
            text = text.replace("{" + index + "}", String.valueOf(args[index]));
        }
        return text;
    }

    private static void saveDefault(JavaPlugin plugin, String path) {
        File file = new File(plugin.getDataFolder(), path);
        if (!file.exists()) {
            plugin.saveResource(path, false);
        }
    }

    private static YamlConfiguration bundled(JavaPlugin plugin, String path) {
        InputStream stream = plugin.getResource(path);
        if (stream == null) {
            return new YamlConfiguration();
        }
        return YamlConfiguration.loadConfiguration(new InputStreamReader(stream, StandardCharsets.UTF_8));
    }
}
