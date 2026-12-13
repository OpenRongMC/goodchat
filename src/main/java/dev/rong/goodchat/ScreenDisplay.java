package dev.rong.goodchat;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.Locale;

/**
 * 屏幕显示：聊天 / Minecraft /title（主标题·副标题）/ ActionBar。
 * 对应原版 /title &lt;player&gt; title|subtitle|actionbar。
 */
public final class ScreenDisplay {
    private ScreenDisplay() {
    }

    public enum Mode {
        CHAT,
        TITLE,
        SUBTITLE,
        ACTIONBAR,
        CHAT_TITLE,
        CHAT_SUBTITLE,
        CHAT_ACTIONBAR,
        TITLE_SUBTITLE,
        ALL;

        public boolean chat() {
            return this == CHAT || this == CHAT_TITLE || this == CHAT_SUBTITLE
                    || this == CHAT_ACTIONBAR || this == ALL;
        }

        public boolean title() {
            return this == TITLE || this == CHAT_TITLE || this == TITLE_SUBTITLE || this == ALL;
        }

        public boolean subtitle() {
            return this == SUBTITLE || this == CHAT_SUBTITLE || this == TITLE_SUBTITLE || this == ALL;
        }

        public boolean actionBar() {
            return this == ACTIONBAR || this == CHAT_ACTIONBAR || this == ALL;
        }

        public String label() {
            return switch (this) {
                case CHAT -> "仅聊天";
                case TITLE -> "屏幕标题 /title";
                case SUBTITLE -> "副标题 subtitle";
                case ACTIONBAR -> "ActionBar";
                case CHAT_TITLE -> "聊天+标题";
                case CHAT_SUBTITLE -> "聊天+副标题";
                case CHAT_ACTIONBAR -> "聊天+ActionBar";
                case TITLE_SUBTITLE -> "标题+副标题";
                case ALL -> "全部(聊天+标题+副标题+栏)";
            };
        }

        public static Mode parse(String raw) {
            if (raw == null || raw.isBlank()) return CHAT;
            String k = raw.trim().toLowerCase(Locale.ROOT)
                    .replace('-', '_')
                    .replace('+', '_')
                    .replace(' ', '_');
            return switch (k) {
                case "chat", "聊天", "message" -> CHAT;
                case "title", "屏幕标题", "main" -> TITLE;
                case "subtitle", "副标题", "sub" -> SUBTITLE;
                case "actionbar", "action_bar", "栏", "ab" -> ACTIONBAR;
                case "chat_title", "chattitle", "聊天_标题", "聊天标题" -> CHAT_TITLE;
                case "chat_subtitle", "chatsubtitle", "聊天_副标题" -> CHAT_SUBTITLE;
                case "chat_actionbar", "chatactionbar", "聊天_栏" -> CHAT_ACTIONBAR;
                case "title_subtitle", "titlesubtitle", "标题_副标题" -> TITLE_SUBTITLE;
                case "all", "全部", "everything" -> ALL;
                default -> CHAT;
            };
        }
    }

    private static final Title.Times DEFAULT_TIMES = Title.Times.times(
            Duration.ofMillis(250),
            Duration.ofMillis(2500),
            Duration.ofMillis(500)
    );

    /** 发送：chat 用 fullChat；屏幕标题用 titleMain；副标题用 titleSub（可空）；ActionBar 用 action。 */
    public static void send(Player player, Mode mode, Component fullChat,
                            Component titleMain, Component titleSub, Component action) {
        if (player == null || mode == null) return;
        if (mode.chat() && fullChat != null) {
            player.sendMessage(fullChat);
        }
        Component main = titleMain == null ? Component.empty() : titleMain;
        Component sub = titleSub == null ? Component.empty() : titleSub;
        if (mode.title() || mode.subtitle()) {
            Component t = mode.title() ? main : Component.empty();
            Component s = mode.subtitle() ? (mode.title() ? sub : main) : Component.empty();
            // 仅副标题模式：把主内容放到 subtitle，title 留空
            if (mode == Mode.SUBTITLE || mode == Mode.CHAT_SUBTITLE) {
                t = Component.empty();
                s = main;
            }
            player.showTitle(Title.title(t, s, DEFAULT_TIMES));
        }
        if (mode.actionBar()) {
            Component ab = action != null ? action : main;
            player.sendActionBar(ab == null ? Component.empty() : ab);
        }
    }

    public static void sendMini(Player player, Mode mode, String chatMini, String titleMini, String subMini) {
        Component chat = chatMini == null || chatMini.isBlank() ? null : Texts.style(chatMini);
        Component title = titleMini == null || titleMini.isBlank() ? Component.empty() : Texts.style(titleMini);
        Component sub = subMini == null || subMini.isBlank() ? Component.empty() : Texts.style(subMini);
        Component action = titleMini == null || titleMini.isBlank()
                ? (chatMini == null ? Component.empty() : Texts.style(chatMini))
                : Texts.style(titleMini);
        send(player, mode, chat, title, sub, action);
    }
}
