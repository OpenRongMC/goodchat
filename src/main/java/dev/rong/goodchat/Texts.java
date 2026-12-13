package dev.rong.goodchat;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Texts {
    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final LegacyComponentSerializer AMPERSAND = LegacyComponentSerializer.builder()
            .character('&')
            .hexColors()
            .build();
    private static final LegacyComponentSerializer SECTION = LegacyComponentSerializer.legacySection();
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final Pattern HEX = Pattern.compile("&#([A-Fa-f0-9]{6})");

    private Texts() {
    }

    public static Component style(String raw) {
        String text = raw == null ? "" : raw.replace("\r\n", "\n");
        if (text.indexOf('<') >= 0 && text.indexOf('>') > text.indexOf('<')) {
            try {
                return MINI.deserialize(legacyCodesToMini(text));
            } catch (RuntimeException ignored) {
            }
        }
        if (text.indexOf('§') >= 0) {
            return SECTION.deserialize(text);
        }
        return AMPERSAND.deserialize(text);
    }

    public static String plain(Component component) {
        return PLAIN.serialize(component);
    }

    public static String applyVars(String raw, Map<String, String> vars) {
        if (raw == null) {
            return "";
        }
        String text = raw;
        if (vars != null) {
            for (Map.Entry<String, String> entry : vars.entrySet()) {
                text = text.replace("%" + entry.getKey() + "%", safe(entry.getValue()));
                text = text.replace("<" + entry.getKey() + ">", safe(entry.getValue()));
            }
        }
        return text;
    }

    public static String applyPapi(Player player, String raw) {
        if (raw == null || player == null) {
            return raw == null ? "" : raw;
        }
        try {
            if (org.bukkit.Bukkit.getPluginManager().getPlugin("PlaceholderAPI") == null) {
                return raw;
            }
            return me.clip.placeholderapi.PlaceholderAPI.setPlaceholders(player, raw);
        } catch (Throwable ignored) {
            return raw;
        }
    }

    private static String legacyCodesToMini(String text) {
        Matcher hex = HEX.matcher(text);
        String converted = hex.replaceAll("<#$1>");
        StringBuilder builder = new StringBuilder(converted.length());
        for (int i = 0; i < converted.length(); i++) {
            char current = converted.charAt(i);
            if ((current == '&' || current == '§') && i + 1 < converted.length()) {
                String tag = miniTag(converted.charAt(i + 1));
                if (tag != null) {
                    builder.append(tag);
                    i++;
                    continue;
                }
            }
            builder.append(current);
        }
        return builder.toString();
    }

    private static String miniTag(char code) {
        return switch (Character.toLowerCase(code)) {
            case '0' -> "<black>";
            case '1' -> "<dark_blue>";
            case '2' -> "<dark_green>";
            case '3' -> "<dark_aqua>";
            case '4' -> "<dark_red>";
            case '5' -> "<dark_purple>";
            case '6' -> "<gold>";
            case '7' -> "<gray>";
            case '8' -> "<dark_gray>";
            case '9' -> "<blue>";
            case 'a' -> "<green>";
            case 'b' -> "<aqua>";
            case 'c' -> "<red>";
            case 'd' -> "<light_purple>";
            case 'e' -> "<yellow>";
            case 'f' -> "<white>";
            case 'k' -> "<obfuscated>";
            case 'l' -> "<bold>";
            case 'm' -> "<strikethrough>";
            case 'n' -> "<underlined>";
            case 'o' -> "<italic>";
            case 'r' -> "<reset>";
            default -> null;
        };
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
