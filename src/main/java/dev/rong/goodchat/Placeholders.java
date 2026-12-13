package dev.rong.goodchat;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
public final class Placeholders {
    private Placeholders() {}

    public static void register(GoodChatPlugin plugin) {
        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") == null) return;
        try {
            new Expansion(plugin).register();
            plugin.getLogger().info("PlaceholderAPI 变量已注册 (goodchat_*)");
        } catch (Throwable t) {
            plugin.getLogger().warning("PAPI 注册失败: " + t.getMessage());
        }
    }

    private static final class Expansion extends PlaceholderExpansion {
        private final GoodChatPlugin plugin;

        Expansion(GoodChatPlugin plugin) {
            this.plugin = plugin;
        }

        @Override
        public String getIdentifier() {
            return "goodchat";
        }

        @Override
        public String getAuthor() {
            return "ycrrongos";
        }

        @Override
        public String getVersion() {
            return plugin.getDescription().getVersion();
        }

        @Override
        public boolean persist() {
            return true;
        }

        @Override
        public String onPlaceholderRequest(Player player, String params) {
            if (player == null || params == null) return "";
            return switch (params.toLowerCase()) {
                case "channel" -> plugin.channels().active(player);
                case "title" -> {
                    var t = plugin.titles().resolve(player);
                    yield Texts.plain(Texts.style(t.display()));
                }
                case "group" -> plugin.settings().group(player).display();
                case "group_id" -> plugin.settings().group(player).id();
                case "nickname" -> plugin.nicknames().display(player);
                case "chat_count", "level_count" -> String.valueOf(plugin.levels().count(player));
                case "listening" -> String.join(",", plugin.channels().listening(player));
                case "server" -> plugin.settings().serverId();
                default -> "";
            };
        }
    }
}
