package dev.rong.goodchat;

import org.bukkit.entity.Player;

/** 兼容入口：发言计数与头衔规则交给 TitleRuleService。 */
public final class LevelService {
    private final GoodChatPlugin plugin;

    public LevelService(GoodChatPlugin plugin) {
        this.plugin = plugin;
    }

    public void onChat(Player player) {
        if (plugin.titleRules() != null) {
            plugin.titleRules().onChat(player);
        }
    }

    public int count(Player player) {
        return plugin.storage().getChatCount(player.getUniqueId());
    }
}
