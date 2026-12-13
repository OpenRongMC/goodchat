package dev.rong.goodchat;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class MentionService {
    private static final Pattern LOCAL_AT = Pattern.compile("@(?:\"([^\"]+)\"|([\\p{L}\\p{N}_-]+))");
    private static final Pattern AT = Pattern.compile("@([A-Za-z0-9_]{3,16})");
    private final GoodChatPlugin plugin;

    public MentionService(GoodChatPlugin plugin) {
        this.plugin = plugin;
    }

    /** 扫描所有 @名字（不要求本服在线），用于跨服提醒转发。 */
    public static java.util.List<String> scan(String message) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (message == null || message.isBlank()) return out;
        Matcher matcher = AT.matcher(message);
        while (matcher.find()) {
            String name = matcher.group(1);
            if (!out.contains(name)) out.add(name);
        }
        return out;
    }

    public String apply(Player sender, String message, Set<Player> mentionedOut) {
        if (!plugin.settings().mentionEnabled() || !Perms.has(sender, "goodchat.mention")) {
            return message;
        }
        Matcher matcher = LOCAL_AT.matcher(message);
        StringBuffer sb = new StringBuffer();
        Set<String> seen = new HashSet<>();
        while (matcher.find()) {
            String name = matcher.group(1) == null ? matcher.group(2) : matcher.group(1);
            Player target = findTarget(name);
            String shown = target == null || !canMention(sender, target) ? name : plugin.nicknames().display(target, "mention");
            String highlight = Texts.applyVars(plugin.settings().mentionHighlight(), Map.of("name", shown));
            matcher.appendReplacement(sb, Matcher.quoteReplacement(highlight));
            if (target != null && canMention(sender, target) && seen.add(target.getUniqueId().toString())) {
                if (target.getUniqueId().equals(sender.getUniqueId())) {
                    continue;
                }
                mentionedOut.add(target);

            }
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private Player findTarget(String name) {
        Player exact = Bukkit.getPlayerExact(name);
        if (exact != null) return exact;
        Player match = null;
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (Texts.plain(Texts.style(plugin.nicknames().display(online))).equalsIgnoreCase(name)) {
                if (match != null) return null;
                match = online;
            }
        }
        return match;
    }

    public boolean canMention(Player sender, Player target) {
        if (sender == null || target == null || sender.getUniqueId().equals(target.getUniqueId())) return false;
        String mode = plugin.getConfig().getString("mention.targets.mode", "all").toLowerCase(Locale.ROOT);
        var allow = plugin.getConfig().getStringList("mention.targets.allow");
        var deny = plugin.getConfig().getStringList("mention.targets.deny");
        String id = target.getUniqueId().toString();
        if (deny.stream().anyMatch(s -> s.equalsIgnoreCase(id) || s.equalsIgnoreCase(target.getName()))) return false;
        return switch (mode) {
            case "friends" -> plugin.storage().friends(sender.getUniqueId()).contains(target.getUniqueId());
            case "same-channel" -> plugin.channels().listening(target).stream()
                    .anyMatch(plugin.channels().speaking(sender)::contains);
            case "permission" -> target.hasPermission(plugin.getConfig().getString("mention.targets.permission", "goodchat.mention.target"));
            case "list" -> allow.stream().anyMatch(s -> s.equalsIgnoreCase(id) || s.equalsIgnoreCase(target.getName()));
            case "none" -> false;
            default -> true;
        };
    }

    public void notifyLocal(Player sender, Player target) {
        notifyMention(sender.getName(), plugin.nicknames().display(sender, "mention"), target);
    }

    /** 别的服转发来的 @ 提醒（BridgeBus 已在主线程调用）。 */
    public void notifyRemote(String senderName, String displayName, Player target) {
        if (!plugin.settings().mentionEnabled() || target == null) return;
        notifyMention(senderName == null ? "?" : senderName, displayName == null ? senderName : displayName, target);
    }

    private void notifyMention(String senderName, String senderNick, Player target) {
        try {
            Sound sound = Sound.valueOf(plugin.settings().mentionSound());
            FoliaTasks.runEntity(plugin, target, () -> target.playSound(target.getLocation(), sound, 1f, 1f));
        } catch (IllegalArgumentException ignored) {
        }
        String displayName = senderNick == null ? senderName : senderNick;
        Map<String, String> vars = Map.of(
                "player", displayName,
                "original_name", senderName,
                "nickname", senderNick == null ? senderName : senderNick,
                "name", target.getName(),
                "target", target.getName()
        );
        String chatLine = Lang.get().get("msg.mentioned",
                "<yellow>{0} 在聊天中提到了你", displayName);
        String titleMini = Texts.applyVars(plugin.settings().mentionTitleFormat(), vars);
        String subMini = Texts.applyVars(plugin.settings().mentionSubtitleFormat(), vars);
        ScreenDisplay.Mode mode = plugin.displayPrefs() == null
                ? ScreenDisplay.Mode.parse(plugin.settings().mentionDisplay())
                : plugin.displayPrefs().mentionMode(target);
        Component chat = Texts.style(chatLine);
        Component title = Texts.style(titleMini);
        Component sub = Texts.style(subMini);
        ScreenDisplay.send(target, mode, chat, title, sub, title);
    }
}
