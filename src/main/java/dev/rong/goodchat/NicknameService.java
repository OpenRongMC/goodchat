package dev.rong.goodchat;

import org.bukkit.entity.Player;

public final class NicknameService {
    public static final java.util.List<String> CONTEXTS = java.util.List.of(
            "chat", "mention", "shout", "private-message", "join-leave", "welcome", "scheduled");

    private final GoodChatPlugin plugin;

    public NicknameService(GoodChatPlugin plugin) {
        this.plugin = plugin;
    }

    public String display(Player player) {
        if (!plugin.settings().nicknameEnabled()) return player.getName();
        String nick = plugin.storage().getNickname(player.getUniqueId());
        return nick == null || nick.isBlank() ? player.getName() : nick;
    }

    public String display(Player player, String context) {
        return mode(player, context).equals("original") ? player.getName() : display(player);
    }

    public String mode(Player player, String context) {
        String personal = plugin.displayPrefs().nicknameMode(player, context);
        if (personal != null) return personal;
        return plugin.getConfig().getString("nickname.contexts." + context, "nickname").equalsIgnoreCase("original")
                ? "original" : "nickname";
    }

    public void setMode(Player player, String context, String mode) {
        if (!plugin.settings().nicknameEnabled() || !Perms.has(player, plugin.settings().nicknamePerm())) {
            throw new IllegalStateException("没有昵称设置权限");
        }
        if (!CONTEXTS.contains(context) || !java.util.List.of("nickname", "original", "default").contains(mode)) {
            throw new IllegalArgumentException("未知场景或显示模式");
        }
        plugin.displayPrefs().setNicknameMode(player, context, mode.equals("default") ? null : mode);
    }

    public void set(Player player, String raw) {
        if (!plugin.settings().nicknameEnabled()) throw new IllegalStateException("disabled");
        if (!Perms.has(player, plugin.settings().nicknamePerm())) throw new IllegalStateException("no permission");
        if (raw == null || raw.equalsIgnoreCase("clear") || raw.equalsIgnoreCase("off")) {
            plugin.storage().setNickname(player.getUniqueId(), "");
            return;
        }
        String plain = Texts.plain(Texts.style(raw));
        if (plain.length() > plugin.settings().nicknameMax()) {
            throw new IllegalArgumentException("too long");
        }
        WordFilter.Result fr = plugin.wordFilter().check(player, plain);
        if (fr.blocked()) throw new IllegalArgumentException("filtered");
        String store = plugin.settings().nicknameMini() ? raw : plain;
        plugin.storage().setNickname(player.getUniqueId(), store);
    }
}
