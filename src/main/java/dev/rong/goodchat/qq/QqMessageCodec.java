package dev.rong.goodchat.qq;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.rong.goodchat.Texts;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Converts between OneBot v11 CQ codes / message segments and clean MC plain text,
 * and strips MiniMessage / item-show tags for outbound QQ messages.
 */
public final class QqMessageCodec {
    private static final Pattern CQ_PATTERN = Pattern.compile("\\[CQ:([a-zA-Z0-9_-]+)(?:,([^\\]]*))?]");
    private static final Pattern SHOW_TAG = Pattern.compile("(?i)<show>[^<]*</show>");
    private static final Pattern LEGACY_CODE = Pattern.compile("(?i)[§&][0-9a-fk-orx]");

    private QqMessageCodec() {
    }

    /** Extract readable text from an OneBot v11 message event (supports both segment array and raw_message). */
    public static String fromOneBotEvent(JsonObject event) {
        if (event == null) return "";
        JsonElement messageEl = event.get("message");
        if (messageEl != null && messageEl.isJsonArray()) {
            StringBuilder sb = new StringBuilder();
            for (JsonElement segEl : messageEl.getAsJsonArray()) {
                if (!segEl.isJsonObject()) continue;
                JsonObject seg = segEl.getAsJsonObject();
                String type = str(seg, "type").toLowerCase(Locale.ROOT);
                JsonObject data = seg.has("data") && seg.get("data").isJsonObject()
                        ? seg.getAsJsonObject("data") : new JsonObject();
                sb.append(renderSegment(type, data));
            }
            String built = sb.toString().trim();
            if (!built.isEmpty()) return built;
        }
        String raw = str(event, "raw_message");
        if (raw.isEmpty() && messageEl != null && messageEl.isJsonPrimitive()) {
            raw = messageEl.getAsString();
        }
        return parseCqText(raw);
    }

    /** Convert CQ-coded OneBot string into readable plain text. */
    public static String parseCqText(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        Matcher m = CQ_PATTERN.matcher(raw);
        StringBuilder out = new StringBuilder();
        int last = 0;
        while (m.find()) {
            out.append(unescapeCq(raw.substring(last, m.start())));
            String type = m.group(1).toLowerCase(Locale.ROOT);
            String params = m.group(2) == null ? "" : m.group(2);
            out.append(renderCqTag(type, params));
            last = m.end();
        }
        out.append(unescapeCq(raw.substring(last)));
        return out.toString().replaceAll(" {2,}", " ").trim();
    }

    /** Strip MiniMessage, item-show tags, and legacy color codes before sending MC chat to QQ. */
    public static String toPlainForQq(String text) {
        if (text == null || text.isEmpty()) return "";
        String replaced = SHOW_TAG.matcher(text).replaceAll("[展示物品]");
        String plain;
        try {
            plain = Texts.plain(Texts.style(replaced));
        } catch (Throwable ignored) {
            plain = replaced;
        }
        plain = LEGACY_CODE.matcher(plain).replaceAll("");
        return plain.replaceAll("[\\r\\n]+", " ").trim();
    }

    private static String renderSegment(String type, JsonObject data) {
        return switch (type) {
            case "text" -> str(data, "text");
            case "at" -> {
                String qq = str(data, "qq");
                String name = str(data, "name");
                if ("all".equalsIgnoreCase(qq)) yield "@全体成员 ";
                yield "@" + (name.isBlank() ? qq : name) + " ";
            }
            case "image" -> "[图片]";
            case "face", "mface" -> "[表情]";
            case "record" -> "[语音]";
            case "video" -> "[视频]";
            case "reply" -> "[回复] ";
            case "forward" -> "[聊天记录]";
            case "file" -> "[文件]";
            case "json", "xml" -> "[卡片消息]";
            case "poke" -> "[戳一戳]";
            default -> "[" + type + "]";
        };
    }

    private static String renderCqTag(String type, String params) {
        return switch (type) {
            case "at" -> {
                String qq = param(params, "qq");
                String name = param(params, "name");
                if ("all".equalsIgnoreCase(qq)) yield "@全体成员 ";
                yield "@" + (name.isBlank() ? qq : name) + " ";
            }
            case "image" -> "[图片]";
            case "face", "mface" -> "[表情]";
            case "record" -> "[语音]";
            case "video" -> "[视频]";
            case "reply" -> "[回复] ";
            case "forward" -> "[聊天记录]";
            case "file" -> "[文件]";
            case "json", "xml" -> "[卡片消息]";
            case "poke" -> "[戳一戳]";
            default -> "[" + type + "]";
        };
    }

    private static String param(String params, String key) {
        if (params == null || params.isEmpty()) return "";
        String prefix = key + "=";
        for (String part : params.split(",")) {
            if (part.startsWith(prefix)) {
                return unescapeCq(part.substring(prefix.length()));
            }
        }
        return "";
    }

    static String unescapeCq(String s) {
        if (s == null || s.isEmpty()) return "";
        return s.replace("&#91;", "[")
                .replace("&#93;", "]")
                .replace("&#44;", ",")
                .replace("&amp;", "&");
    }

    private static String str(JsonObject obj, String key) {
        JsonElement el = obj.get(key);
        return el == null || el.isJsonNull() ? "" : el.getAsString();
    }
}
