package dev.rong.goodchat;

public final class EmoteService {
    private final GoodChatPlugin plugin;

    public EmoteService(GoodChatPlugin plugin) {
        this.plugin = plugin;
    }

    public String apply(String message) {
        return apply(message, false);
    }

    public String apply(String message, boolean miniMessage) {
        if (!plugin.settings().emotesEnabled()) return message;
        String out = message;
        for (var e : plugin.settings().emotes().entrySet()) {
            String value = miniMessage ? e.getValue() : Texts.plain(Texts.style(e.getValue()));
            out = out.replace(e.getKey(), value);
        }
        return out;
    }
}
