package dev.rong.goodchat.command;

import dev.rong.goodchat.GoodChatPlugin;
import dev.rong.goodchat.ScreenDisplay;
import dev.rong.goodchat.Texts;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class ShoutCommand implements CommandExecutor, TabCompleter {
    private final GoodChatPlugin plugin;

    public ShoutCommand(GoodChatPlugin plugin) {
        this.plugin = plugin;
    }

    private static final List<String> MODE_KEYS = List.of(
            "title", "subtitle", "actionbar", "chat", "chat_title", "all", "display=");

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("仅玩家");
            return true;
        }
        if (args.length < 2) {
            player.sendMessage(Texts.style("<gray>用法: /shout <类型> [--title|--subtitle|--actionbar|--display=模式] <消息>"));
            return true;
        }
        String megaId = args[0];
        ScreenDisplay.Mode mode = ScreenDisplay.Mode.CHAT;
        List<String> rest = new ArrayList<>(Arrays.asList(args).subList(1, args.length));
        while (!rest.isEmpty()) {
            String first = rest.get(0);
            if (first.startsWith("--")) {
                String flag = first.substring(2).toLowerCase(Locale.ROOT);
                String value = null;
                int eq = flag.indexOf('=');
                if (eq >= 0) {
                    value = flag.substring(eq + 1);
                    flag = flag.substring(0, eq);
                }
                switch (flag) {
                    case "title", "screen" -> mode = ScreenDisplay.Mode.TITLE;
                    case "subtitle" -> mode = ScreenDisplay.Mode.SUBTITLE;
                    case "actionbar", "ab" -> mode = ScreenDisplay.Mode.ACTIONBAR;
                    case "chat" -> mode = ScreenDisplay.Mode.CHAT;
                    case "display" -> mode = ScreenDisplay.Mode.parse(value);
                    default -> {
                        player.sendMessage(Texts.style("<red>未知显示参数: --" + flag));
                        return true;
                    }
                }
                rest.remove(0);
                continue;
            }
            // 兼容: /shout <id> title <消息>
            if (rest.size() >= 2 && isModeWord(first)) {
                mode = ScreenDisplay.Mode.parse(first);
                rest.remove(0);
            }
            break;
        }
        if (rest.isEmpty()) {
            player.sendMessage(Texts.style("<gray>用法: /shout <类型> [--title] <消息>"));
            return true;
        }
        String msg = String.join(" ", rest);
        player.sendMessage(Texts.style("<gray>" + plugin.megaphones().shout(player, megaId, msg, mode)));
        return true;
    }

    private static boolean isModeWord(String raw) {
        String k = raw.toLowerCase(Locale.ROOT);
        return switch (k) {
            case "title", "subtitle", "actionbar", "ab", "chat", "all",
                 "chat_title", "chat_subtitle", "chat_actionbar", "title_subtitle" -> true;
            default -> false;
        };
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> out = new ArrayList<>(plugin.settings().megaphones().keySet());
            String p = args[0].toLowerCase(Locale.ROOT);
            out.removeIf(s -> !s.startsWith(p));
            return out;
        }
        if (args.length == 2) {
            String p = args[1].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (String key : MODE_KEYS) {
                String candidate = "--" + key;
                if (candidate.startsWith(p)) out.add(candidate);
            }
            return out;
        }
        return List.of();
    }
}
