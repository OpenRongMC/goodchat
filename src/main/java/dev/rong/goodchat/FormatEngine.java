package dev.rong.goodchat;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.entity.Player;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

public final class FormatEngine {
    private static final Pattern SHOW = Pattern.compile("(?i)<show>([^<]{1,80})</show>");
    private final GoodChatPlugin plugin;

    public FormatEngine(GoodChatPlugin plugin) {
        this.plugin = plugin;
    }

    public Component format(Player player, String channelId, String messageBody) {
        Settings.ChannelDef channel = plugin.channels().get(channelId);
        String channelDisplay = channel == null ? channelId : channel.display();
        TitleService.Resolved title = plugin.titles().resolve(player);
        String nick = plugin.nicknames().display(player, "chat");

        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("player", player.getName());
        vars.put("nickname", nick);
        vars.put("name", nick);
        vars.put("original_name", player.getName());
        Settings.ChatGroup group = plugin.settings().group(player);
        vars.put("group", group.display());
        vars.put("group_id", group.id());
        vars.put("uuid", player.getUniqueId().toString());
        vars.put("server", plugin.settings().serverId());
        vars.put("channel", Texts.plain(Texts.style(channelDisplay)));
        vars.put("channel_raw", channelDisplay);
        vars.put("title", title.display());
        vars.put("title_hover", title.hover() == null ? "" : title.hover());
        vars.put("message", "\uE000GOODCHAT_MESSAGE\uE001");

        String prefixRaw = Texts.applyPapi(player, Texts.applyVars(plugin.settings().formatPrefix(), vars));
        prefixRaw = prefixRaw.replace(Texts.plain(Texts.style(channelDisplay)), channelDisplay);
        String nameRaw = Texts.applyPapi(player, Texts.applyVars(plugin.settings().formatName(), vars));
        String msgRaw = Texts.applyPapi(player, Texts.applyVars(plugin.settings().formatMessage(), vars));

        String hoverP = Texts.applyPapi(player, Texts.applyVars(plugin.settings().hoverPrefix(), vars));
        String hoverN = Texts.applyPapi(player, Texts.applyVars(plugin.settings().hoverName(), vars));
        String hoverM = Texts.applyPapi(player, Texts.applyVars(plugin.settings().hoverMessage(), vars));

        String marker = "\uE000GOODCHAT_MESSAGE\uE001";
        int at = msgRaw.indexOf(marker);
        Component message = at < 0 ? Texts.style(msgRaw) : Texts.style(msgRaw.substring(0, at))
                .append(renderMessage(player, messageBody))
                .append(Texts.style(msgRaw.substring(at + marker.length())));
        return withHover(Texts.style(prefixRaw), hoverP)
                .append(withHover(Texts.style(nameRaw), hoverN))
                .append(withHover(message, hoverM));
    }

    private Component renderMessage(Player player, String raw) {
        boolean mini = plugin.getConfig().getBoolean("format.chat-minimessage", false)
                && Perms.has(player, "goodchat.chat.minimessage");
        if (!plugin.settings().itemShowEnabled()
                || !plugin.getConfig().getBoolean("item-show.show-tags", true)
                || !Perms.has(player, "goodchat.item")) return mini ? Texts.style(raw) : Component.text(raw);
        var matcher = SHOW.matcher(raw);
        Component result = Component.empty();
        int previous = 0, count = 0;
        int max = Math.max(0, plugin.getConfig().getInt("item-show.max-show-tags", 3));
        while (matcher.find() && count < max) {
            result = result.append(mini ? Texts.style(raw.substring(previous, matcher.start()))
                    : Component.text(raw.substring(previous, matcher.start())));
            result = result.append(plugin.itemHover().showComponent(player, matcher.group(1)));
            previous = matcher.end(); count++;
        }
        return result.append(mini ? Texts.style(raw.substring(previous)) : Component.text(raw.substring(previous)));
    }

    private static Component withHover(Component base, String hoverMini) {
        if (hoverMini == null || hoverMini.isBlank()) return base;
        return base.hoverEvent(HoverEvent.showText(Texts.style(hoverMini)));
    }
}
