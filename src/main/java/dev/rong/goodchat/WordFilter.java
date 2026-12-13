package dev.rong.goodchat;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class WordFilter {
    private final GoodChatPlugin plugin;

    public WordFilter(GoodChatPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean configurationLocked() {
        return plugin.getConfig().getBoolean("filter.fixed");
    }

    public Result check(CommandSender sender, String message) {
        // 整个违禁词系统关闭：不过滤、不计数、不处置
        if (!plugin.settings().filterEnabled()) {
            return Result.ok(message);
        }
        if (bypassAllowed(sender)) {
            return Result.ok(message);
        }
        List<String> words = new ArrayList<>(plugin.settings().filterWords());
        words.addAll(plugin.storage().extraFilterWords());
        String out = message;
        boolean hit = false;
        String firstWord = null;
        for (String word : words) {
            if (word == null || word.isBlank()) {
                continue;
            }
            if (out.toLowerCase(Locale.ROOT).contains(word.toLowerCase(Locale.ROOT))) {
                hit = true;
                if (firstWord == null) {
                    firstWord = word;
                }
                if ("block".equalsIgnoreCase(plugin.settings().filterAction())) {
                    record(sender, firstWord);
                    return Result.block();
                }
                out = out.replaceAll("(?i)" + java.util.regex.Pattern.quote(word),
                        java.util.regex.Matcher.quoteReplacement(plugin.settings().filterReplacement()));
            }
        }
        if (!hit) {
            return Result.ok(out);
        }
        record(sender, firstWord);
        if ("warn".equalsIgnoreCase(plugin.settings().filterAction())) {
            return Result.warn(out);
        }
        return Result.ok(out);
    }

    /**
     * 是否允许绕过过滤：
     * - 没有 goodchat.bypass.filter：不绕过
     * - op-strict=false：有权限就放过（OP 可随便发）
     * - op-strict=true：OP / goodchat.admin 也照样过滤；控制台始终放行
     */
    private boolean bypassAllowed(CommandSender sender) {
        if (!Perms.bypassFilter(sender)) {
            return false;
        }
        if (!plugin.settings().filterOpStrict()) {
            return true;
        }
        if (!(sender instanceof Player player)) {
            return true;
        }
        return !(player.isOp() || player.hasPermission("goodchat.admin"));
    }

    private void record(CommandSender sender, String word) {
        if (plugin.violations() != null) {
            plugin.violations().record(sender, word);
        }
    }

    public record Result(boolean blocked, boolean warned, String text) {
        public static Result ok(String text) {
            return new Result(false, false, text);
        }

        public static Result block() {
            return new Result(true, false, "");
        }

        public static Result warn(String text) {
            return new Result(false, true, text);
        }
    }
}
