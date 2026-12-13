package dev.rong.goodchat.command;

import dev.rong.goodchat.GoodChatPlugin;
import dev.rong.goodchat.Lang;
import dev.rong.goodchat.NicknameService;
import dev.rong.goodchat.Perms;
import dev.rong.goodchat.PlayerMode;
import dev.rong.goodchat.ScreenDisplay;
import dev.rong.goodchat.Settings;
import dev.rong.goodchat.Texts;
import dev.rong.goodchat.storage.Storage;
import dev.rong.goodchat.ui.Menus;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class ChatCommand implements CommandExecutor, TabCompleter {
    private static final List<String> SUBS = List.of(
            "channel", "mute", "unmute", "title", "shout", "filter", "bridge",
            "security", "unlock", "mode", "nick", "nickmode", "history", "report", "reportlocal",
            "announce", "broadcast", "welcome", "schedule", "spy", "chatban", "channelban", "channelhear", "level",
            "group", "profile", "channelcondition", "preview", "qq", "reload", "about", "help"
    );

    private final GoodChatPlugin plugin;

    public ChatCommand(GoodChatPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            if (sender instanceof Player player) {
                if (!Perms.has(player, "goodchat.use")) {
                    tell(sender, Lang.get().raw("msg.no-permission", "没有权限"));
                    return true;
                }
                Menus.open(player);
                return true;
            }
            help(sender);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        String[] rest = Arrays.copyOfRange(args, 1, args.length);
        return switch (sub) {
            case "help" -> { help(sender); yield true; }
            case "about", "version", "作者" -> { about(sender); yield true; }
            case "mode" -> mode(sender);
            case "channel", "ch" -> channel(sender, rest);
            case "mute" -> mute(sender, rest, true);
            case "unmute" -> mute(sender, rest, false);
            case "title" -> title(sender, rest);
            case "group" -> group(sender, rest);
            case "profile" -> profile(sender, rest);
            case "channelcondition" -> channelCondition(sender, rest);
            case "preview" -> preview(sender, rest);
            case "qq" -> qq(sender, rest);
            case "shout", "喇叭" -> shout(sender, rest);
            case "filter" -> filter(sender, rest);
            case "bridge" -> bridge(sender, rest);
            case "security", "安全锁" -> security(sender, rest);
            case "unlock" -> {
                if (plugin.securityLock() != null) plugin.securityLock().unlock(sender, rest);
                else tell(sender, "安全锁未启用");
                yield true;
            }
            case "nick", "nickname" -> nick(sender, rest);
            case "nickmode" -> nickMode(sender, rest);
            case "history" -> history(sender, rest);
            case "report" -> report(sender, rest);
            case "reportlocal" -> reportLocal(sender, rest);
            case "announce", "公告" -> announce(sender, rest);
            case "broadcast", "bc", "定时广播" -> broadcast(sender, rest);
            case "welcome", "欢迎" -> welcome(sender, rest);
            case "schedule", "定时", "定时消息" -> schedule(sender, rest);
            case "spy" -> spy(sender, rest);
            case "chatban" -> chatBan(sender, rest);
            case "channelban" -> channelBan(sender, rest);
            case "channelhear" -> channelHear(sender, rest);
            case "level" -> level(sender);
            case "reload" -> reload(sender);
            default -> {
                tell(sender, Lang.get().raw("msg.unknown-sub", "未知子命令") + " (" + args[0] + ")");
                help(sender);
                yield true;
            }
        };
    }

    private boolean mode(CommandSender sender) {
        if (!(sender instanceof Player player)) { tell(sender, "仅玩家"); return true; }
        if (!Perms.canComplex(player)) { tell(sender, Lang.get().raw("msg.no-permission", "没有权限")); return true; }
        PlayerMode.toggle(player);
        tell(sender, PlayerMode.complex(player) ? PlayerMode.complexLabel() : PlayerMode.simpleLabel());
        return true;
    }

    private boolean group(CommandSender sender, String[] args) {
        if (!Perms.has(sender, "goodchat.admin")) { tell(sender, "没有用户组管理权限"); return true; }
        if (args.length == 0 || args[0].equalsIgnoreCase("list")) {
            var section = plugin.getConfig().getConfigurationSection("chat-groups");
            tell(sender, "用户组: " + (section == null ? "无" : String.join(", ", section.getKeys(false))));
            if (section != null) for (String id : section.getKeys(false)) {
                tell(sender, id + " → " + section.getString(id + ".display", id)
                        + " · 权限 " + section.getString(id + ".permission", "")
                        + " · 指定玩家 " + section.getStringList(id + ".players").size());
            }
            tell(sender, "用法: /gchat group set <组ID> <显示名> | permission <组ID> <权限节点或-> | assign <玩家> <组ID> | clear <玩家> | delete <组ID>");
            return true;
        }
        String op = args[0].toLowerCase(Locale.ROOT);
        if (op.equals("assign") || op.equals("clear")) {
            if (args.length < (op.equals("assign") ? 3 : 2)) { tell(sender, "参数不足"); return true; }
            UUID target = knownPlayerId(args[1]);
            if (target == null) { tell(sender, "找不到玩家"); return true; }
            String id = op.equals("assign") ? args[2].toLowerCase(Locale.ROOT) : "";
            if (!id.isEmpty() && !plugin.getConfig().isConfigurationSection("chat-groups." + id)) {
                tell(sender, "用户组不存在"); return true;
            }
            var groups = plugin.getConfig().getConfigurationSection("chat-groups");
            if (groups != null) for (String key : groups.getKeys(false)) {
                String path = "chat-groups." + key + ".players";
                List<String> players = new ArrayList<>(plugin.getConfig().getStringList(path));
                players.removeIf(name -> name.equalsIgnoreCase(target.toString()) || name.equalsIgnoreCase(args[1]));
                if (key.equals(id)) players.add(target.toString());
                plugin.getConfig().set(path, players);
            }
        } else if (op.equals("set") && args.length >= 3) {
            String id = args[1].toLowerCase(Locale.ROOT);
            if (!id.matches("[a-z0-9_-]{1,32}")) { tell(sender, "组ID只能使用小写字母、数字、_、-"); return true; }
            plugin.getConfig().set("chat-groups." + id + ".display", String.join(" ", Arrays.copyOfRange(args, 2, args.length)));
            if (!plugin.getConfig().contains("chat-groups." + id + ".permission")) plugin.getConfig().set("chat-groups." + id + ".permission", "");
        } else if (op.equals("permission") && args.length == 3) {
            String id = args[1].toLowerCase(Locale.ROOT);
            if (!plugin.getConfig().isConfigurationSection("chat-groups." + id)) { tell(sender, "用户组不存在"); return true; }
            plugin.getConfig().set("chat-groups." + id + ".permission", args[2].equals("-") ? "" : args[2]);
        } else if (op.equals("delete") && args.length == 2) {
            plugin.getConfig().set("chat-groups." + args[1].toLowerCase(Locale.ROOT), null);
        } else { tell(sender, "参数错误，使用 /gchat group list 查看用法"); return true; }
        plugin.saveConfig();
        plugin.reloadAll();
        plugin.getLogger().info("用户组管理: " + sender.getName() + " " + String.join(" ", args));
        tell(sender, "用户组已更新");
        return true;
    }

    private boolean profile(CommandSender sender, String[] args) {
        if (args.length >= 2 && args[0].equalsIgnoreCase("approve") && sender instanceof ConsoleCommandSender) {
            Player staff = Bukkit.getPlayerExact(args[1]);
            tell(sender, staff != null && plugin.profiles().approve(staff.getUniqueId()) ? "已批准一次资料查询" : "没有有效申请");
            return true;
        }
        if (!(sender instanceof Player player)) { tell(sender, "仅玩家可查看资料；控制台可批准申请"); return true; }
        if (args.length >= 2 && args[0].equalsIgnoreCase("bio")) {
            try {
                plugin.profiles().setBio(player, args[1].equalsIgnoreCase("clear") ? "" : String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
                tell(sender, "个人介绍已更新");
            } catch (IllegalArgumentException | IllegalStateException ex) { tell(sender, ex.getMessage()); }
            return true;
        }
        if (args.length >= 2 && args[0].equalsIgnoreCase("view")) {
            if (!Perms.has(sender, "goodchat.profile.inspect")) { tell(sender, "没有资料查询权限"); return true; }
            UUID target = knownPlayerId(args[1]);
            if (target == null) { tell(sender, "找不到玩家"); return true; }
            if (!plugin.profiles().consumeApproval(player.getUniqueId(), target)) {
                plugin.profiles().request(player, target);
                tell(sender, "已向控制台申请查看，需执行 /gchat profile approve " + player.getName());
                return true;
            }
            showProfile(sender, target);
            return true;
        }
        showProfile(sender, player.getUniqueId());
        tell(sender, "可用: /gchat profile bio <介绍|clear>；/gchat nick <昵称>；/gchat profile view <玩家>（控制台授权）");
        return true;
    }

    private boolean channelCondition(CommandSender sender, String[] args) {
        if (!Perms.has(sender, "goodchat.admin")) { tell(sender, "没有频道管理权限"); return true; }
        if (args.length < 1 || plugin.channels().get(args[0]) == null) {
            tell(sender, "用法: /gchat channelcondition <频道> [group|title|playtime-minutes|permission] [值|clear]");
            return true;
        }
        String path = "channel-conditions." + args[0].toLowerCase(Locale.ROOT);
        if (args.length == 1) {
            var section = plugin.getConfig().getConfigurationSection(path);
            tell(sender, "频道条件 " + args[0] + ": " + (section == null ? "无" : section.getValues(false)));
            return true;
        }
        if (args.length != 3 || !List.of("group", "title", "playtime-minutes", "permission").contains(args[1])) {
            tell(sender, "用法: /gchat channelcondition <频道> <group|title|playtime-minutes|permission> <值|clear>");
            return true;
        }
        Object value = args[2].equalsIgnoreCase("clear") ? null : args[2];
        if (value != null && args[1].equals("playtime-minutes")) {
            try { value = Math.max(0, Integer.parseInt(args[2])); }
            catch (NumberFormatException ex) { tell(sender, "时长必须为数字"); return true; }
        }
        plugin.getConfig().set(path + "." + args[1], value);
        plugin.saveConfig();
        plugin.reloadAll();
        plugin.getLogger().info("频道条件修改: " + sender.getName() + " " + String.join(" ", args));
        tell(sender, "频道条件已更新");
        return true;
    }

    private boolean qq(CommandSender sender, String[] args) {
        if (!Perms.has(sender, "goodchat.admin")) { tell(sender, "没有群服互联管理权限"); return true; }
        if (plugin.qqBridge() == null) { tell(sender, "群服互联尚未初始化"); return true; }
        if (args.length == 0 || args[0].equalsIgnoreCase("status")) {
            tell(sender, "QQ 群服互联: " + plugin.qqBridge().status());
            tell(sender, "自动停用后仅控制台可执行 /gchat qq enable <连接key>；群 token 由 OneBot 验证后在控制台显示");
            return true;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("enable") && sender instanceof ConsoleCommandSender) {
            try { plugin.qqBridge().reenable(args[1]); tell(sender, "已重新启用群服互联"); }
            catch (Exception ex) { tell(sender, ex.getMessage()); }
            return true;
        }
        tell(sender, "仅控制台可使用 /gchat qq enable <连接key>");
        return true;
    }

    private boolean preview(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) { tell(sender, "仅玩家可查看自己的显示效果"); return true; }
        String channel = plugin.channels().active(player);
        if (channel.isBlank() || plugin.channels().get(channel) == null) channel = "global";
        String message = args.length == 0 ? "这是一条聊天显示效果预览" : String.join(" ", args);
        player.sendMessage(Texts.style("<aqua>以下仅你可见，未实际发送："));
        player.sendMessage(plugin.formatEngine().format(player, channel, message));
        player.sendMessage(Texts.style("<gray>头顶头衔效果：").append(
                Texts.style(plugin.titles().overheadText(player))));
        return true;
    }

    private void showProfile(CommandSender sender, UUID target) {
        Player online = Bukkit.getPlayer(target);
        var offline = Bukkit.getOfflinePlayer(target);
        tell(sender, "资料: " + (offline.getName() == null ? target : offline.getName()) + " · UUID " + target);
        if (online != null) tell(sender, "昵称: " + plugin.nicknames().display(online)
                + " · 组: " + plugin.settings().group(online).display());
        tell(sender, "介绍: " + plugin.profiles().bio(target));
        tell(sender, "头衔: " + String.join(", ", plugin.storage().getEquippedTitles(target))
                + " · 发言: " + plugin.storage().getChatCount(target));
    }

    private boolean channel(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) { tell(sender, "仅玩家"); return true; }
        if (args.length == 0) {
            tell(sender, Lang.get().get("msg.channel-now", "主频道 {0}；收听 {1}",
                    plugin.channels().active(player), String.join(",", plugin.channels().listening(player))));
            return true;
        }
        if (args[0].equalsIgnoreCase("listen") && args.length >= 3) {
            boolean on = args[2].equalsIgnoreCase("on") || args[2].equals("开");
            try {
                plugin.channels().setListen(player, args[1], on);
                tell(sender, Lang.get().get("msg.listen-set", "收听 {0}: {1}", args[1], on ? "开" : "关"));
            } catch (Exception ex) { tell(sender, ex.getMessage()); }
            return true;
        }
        if (args[0].equalsIgnoreCase("join") && args.length >= 2) {
            try {
                plugin.channels().joinWithPassword(player, args[1], args.length >= 3 ? args[2] : "");
                tell(sender, Lang.get().get("msg.channel-set", "主频道: {0}", args[1]));
            } catch (Exception ex) { tell(sender, ex.getMessage()); }
            return true;
        }
        try {
            plugin.channels().setActive(player, args[0]);
            tell(sender, Lang.get().get("msg.channel-set", "主频道: {0}", args[0]));
        } catch (Exception ex) { tell(sender, ex.getMessage()); }
        return true;
    }

    private boolean mute(CommandSender sender, String[] args, boolean mute) {
        if (!(sender instanceof Player player)) { tell(sender, "仅玩家"); return true; }
        if (args.length < 1) { tell(sender, "用法: /gchat mute|unmute <玩家>"); return true; }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) { tell(sender, "玩家不在线"); return true; }
        if (mute) {
            try {
                plugin.mutes().mute(player, target.getUniqueId());
                tell(sender, Lang.get().get("msg.muted", "已屏蔽 {0}", args[0]));
            } catch (Exception ex) {
                tell(sender, ex.getMessage());
            }
        } else {
            plugin.mutes().unmute(player, target.getUniqueId());
            tell(sender, Lang.get().get("msg.unmuted", "已取消屏蔽 {0}", args[0]));
        }
        return true;
    }

    private boolean title(CommandSender sender, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("warehouse")) {
            if (!(sender instanceof Player player)) { tell(sender, "仅玩家可查看称号仓库"); return true; }
            new dev.rong.goodchat.ui.TitleWarehouseMenu(plugin).open(player, 0);
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("card")) {
            if (!Perms.has(sender, "goodchat.title.grant")) { tell(sender, "没有头衔卡发放权限"); return true; }
            if (args.length != 4 && args.length != 5) {
                tell(sender, "用法: /gchat title card <玩家> <头衔ID|random:类型> <天数> [数量]"); return true;
            }
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target == null) { tell(sender, "玩家须在线以接收头衔卡"); return true; }
            try {
                int days = Integer.parseInt(args[3]);
                int amount = args.length == 5 ? Integer.parseInt(args[4]) : 1;
                if (amount < 1 || amount > 64) throw new IllegalArgumentException("数量须在 1 至 64 之间");
                var cards = new dev.rong.goodchat.TitleCardService(plugin);
                var card = args[2].startsWith("random:")
                        ? cards.random(args[2].substring(7), days) : cards.create(args[2], days);
                card.setAmount(amount);
                var overflow = target.getInventory().addItem(card);
                overflow.values().forEach(item -> target.getWorld().dropItemNaturally(target.getLocation(), item));
                tell(sender, "已向 " + target.getName() + " 发放 " + amount + " 张头衔卡");
            } catch (NumberFormatException ex) { tell(sender, "天数与数量须为整数"); }
            catch (IllegalArgumentException ex) { tell(sender, ex.getMessage()); }
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("reward")) {
            if (!(sender instanceof Player player)) { tell(sender, "仅玩家"); return true; }
            new dev.rong.goodchat.TitleCardService(plugin).grantCountRewards(player);
            tell(sender, "已检查称号数量奖励");
            return true;
        }
        if (args.length >= 1 && (args[0].equalsIgnoreCase("rules") || args[0].equalsIgnoreCase("rule"))) {
            return titleRules(sender, Arrays.copyOfRange(args, 1, args.length));
        }
        if (args.length > 0 && (args[0].equalsIgnoreCase("grant") || args[0].equalsIgnoreCase("give")
                || args[0].equalsIgnoreCase("overhead"))) {
            if (!Perms.has(sender, "goodchat.title.grant")) { tell(sender, "没有头衔发放权限"); return true; }
            if (args.length < 3 || args.length > 4 || args.length == 4 && !args[3].equalsIgnoreCase("equip")) {
                tell(sender, "用法：/gchat title grant <玩家或UUID> <头衔ID> [equip]；/gchat title overhead <玩家> <头衔ID>");
                return true;
            }
            UUID target = knownPlayerId(args[1]);
            if (target == null) { tell(sender, "找不到玩家，请检查名称或使用 UUID"); return true; }
            try {
                boolean equip = args.length == 4 || args[0].equalsIgnoreCase("overhead");
                plugin.titles().grant(target, args[2], equip);
                if (equip) plugin.refreshOverheadTitles();
                tell(sender, "已向 " + args[1] + " 发放头衔 " + args[2] + (equip ? " 并显示在头顶" : ""));
            } catch (IllegalArgumentException | IllegalStateException exception) {
                tell(sender, exception.getMessage());
            }
            return true;
        }
        if (args.length >= 3 && (args[0].equalsIgnoreCase("equip") || args[0].equalsIgnoreCase("unequip")
                || args[0].equalsIgnoreCase("revoke"))) {
            if (!Perms.has(sender, "goodchat.title.grant")) { tell(sender, "没有头衔管理权限"); return true; }
            UUID target = knownPlayerId(args[1]);
            if (target == null) { tell(sender, "找不到玩家"); return true; }
            String id = args[2].toLowerCase(Locale.ROOT);
            List<String> equipped = new ArrayList<>(plugin.storage().getEquippedTitles(target));
            if (args[0].equalsIgnoreCase("equip")) {
                if (!plugin.storage().ownedTitles(target).contains(id)) { tell(sender, "该玩家尚未获得头衔"); return true; }
                if (!equipped.contains(id)) {
                    if (equipped.size() >= plugin.settings().maxEquippedTitles()) { tell(sender, "佩戴数量已达上限"); return true; }
                    equipped.add(id);
                }
            } else {
                equipped.remove(id);
                if (args[0].equalsIgnoreCase("revoke")) plugin.storage().revokeTitle(target, id);
            }
            plugin.storage().setEquippedTitles(target, equipped);
            plugin.refreshOverheadTitles();
            tell(sender, "已更新 " + args[1] + " 的头衔 " + id);
            plugin.getLogger().info("头衔管理: " + sender.getName() + " " + args[0] + " " + target + " " + id);
            return true;
        }
        if (!(sender instanceof Player player)) { tell(sender, "仅玩家"); return true; }
        if (args.length == 0 || args[0].equalsIgnoreCase("list")) {
            tell(sender, "可用: " + String.join(", ", plugin.titles().available(player).keySet()));
            return true;
        }
        if (args[0].equalsIgnoreCase("clear")) {
            plugin.titles().clear(player);
            tell(sender, "已清除头衔");
            return true;
        }
        if (args[0].equalsIgnoreCase("create") && Perms.has(player, "goodchat.admin") && args.length >= 3) {
            String id = args[1].toLowerCase(Locale.ROOT);
            String display = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
            plugin.storage().upsertTitle(new Storage.TitleRow(id, display, "", ""));
            tell(sender, Lang.get().get("msg.title-created", "已创建头衔 {0}", id));
            return true;
        }
        if (args[0].equalsIgnoreCase("delete") && Perms.has(player, "goodchat.admin") && args.length >= 2) {
            plugin.storage().deleteTitle(args[1]);
            tell(sender, "已删除头衔 " + args[1]);
            return true;
        }
        try {
            plugin.titles().equip(player, args[0]);
            tell(sender, Lang.get().get("msg.title-equip", "已装备头衔: {0}", args[0]));
        } catch (Exception ex) { tell(sender, ex.getMessage()); }
        return true;
    }

    private static String normalizeRuleType(String raw) {
        if (raw == null) return null;
        return switch (raw.toLowerCase(Locale.ROOT)) {
            case "chat_count", "chat", "messages", "发言" -> "chat_count";
            case "playtime", "playtime_minutes", "playtime-minutes", "时长" -> "playtime_minutes";
            case "permission", "perm", "权限" -> "permission";
            case "group", "组" -> "group";
            case "first_join", "first-join", "首次" -> "first_join";
            case "join", "进服" -> "join";
            case "player_kills", "pkills", "击杀玩家" -> "player_kills";
            case "mob_kills", "mkills", "击杀生物" -> "mob_kills";
            case "deaths", "死亡" -> "deaths";
            case "experience_level", "xp_level", "level", "player_level", "等级" -> "experience_level";
            case "world", "世界" -> "world";
            default -> null;
        };
    }

    /** /gchat title rules [add <类型> <头衔> [阈值|权限] | remove <id> | reset] */
    private boolean titleRules(CommandSender sender, String[] args) {
        if (!Perms.has(sender, "goodchat.title.rule") && !Perms.has(sender, "goodchat.title.create")) {
            tell(sender, Lang.get().raw("msg.no-permission", "没有权限"));
            return true;
        }
        if (plugin.runtime() == null) { tell(sender, "运行时内容未加载"); return true; }
        boolean editable = plugin.runtime().canEditTitleRules();
        String sub = args.length == 0 ? "list" : args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("list")) {
            java.util.List<Settings.TitleRule> rules = plugin.runtime().effectiveTitleRules();
            tell(sender, "头衔获取条件 " + rules.size() + " 条" + (editable ? "" : "（config 已锁定）"));
            for (Settings.TitleRule rule : rules) {
                String cond = switch (rule.type().toLowerCase(Locale.ROOT)) {
                    case "chat_count", "chat", "messages" -> "≥" + rule.threshold() + " 条";
                    case "playtime", "playtime_minutes", "playtime-minutes" -> "≥" + rule.threshold() + " 分钟";
                    case "experience_level", "xp_level", "level", "player_level" -> "≥" + rule.threshold() + " 级";
                    case "permission", "perm", "group", "world" -> rule.permission();
                    default -> "";
                };
                tell(sender, "#" + rule.id() + " " + rule.type() + " → " + rule.titleId() + " " + cond);
            }
            if (editable) {
                tell(sender, "用法: /gchat title rules add <类型> <头衔> [阈值|权限] · remove <id> · reset");
            }
            return true;
        }
        if (!editable) { tell(sender, "获取条件已锁定（title-rules.fixed: true）"); return true; }
        try {
            if (sub.equals("reset")) {
                plugin.runtime().resetTitleRulesToConfig();
                tell(sender, "已恢复 config.yml 的获取条件");
                return true;
            }
            if (sub.equals("remove") || sub.equals("del")) {
                if (args.length < 2) { tell(sender, "用法: /gchat title rules remove <id>"); return true; }
                if (plugin.runtime().isFolderTitleRule(args[1])) {
                    tell(sender, "此条件来自 title-rules 文件夹，请直接修改对应 yml 文件并重载"); return true;
                }
                plugin.runtime().removeTitleRule(args[1]);
                tell(sender, "已删除条件 " + args[1]);
                return true;
            }
            if (sub.equals("add")) {
                if (args.length < 3) {
                    tell(sender, "用法: /gchat title rules add <类型> <头衔> [阈值|权限]");
                    tell(sender, "类型: chat_count / playtime / permission / group / first_join / join / player_kills / mob_kills / deaths / experience_level / world");
                    return true;
                }
                String type = normalizeRuleType(args[1]);
                if (type == null) { tell(sender, "未知条件类型"); return true; }
                String titleId = args[2].toLowerCase(Locale.ROOT);
                if (!plugin.settings().builtinTitles().containsKey(titleId)
                        && !plugin.storage().listTitles().containsKey(titleId)) {
                    tell(sender, "头衔不存在: " + titleId); return true;
                }
                int threshold = 0;
                String perm = "";
                if (type.equals("permission") || type.equals("group") || type.equals("world")) {
                    if (args.length < 4) { tell(sender, "请填写权限节点、组 ID 或世界名"); return true; }
                    perm = args[3];
                } else if (type.equals("experience_level") && args.length < 4) {
                    tell(sender, "玩家等级条件必须填写等级阈值"); return true;
                } else if (args.length >= 4) {
                    try {
                        threshold = Math.max(1, Integer.parseInt(args[3]));
                    } catch (NumberFormatException ex) {
                        tell(sender, "阈值要填数字"); return true;
                    }
                }
                String ruleId = "ui-" + type + "-" + titleId + "-" + Long.toString(System.currentTimeMillis(), 36);
                plugin.runtime().addTitleRule(new Settings.TitleRule(
                        ruleId, type, titleId, threshold, perm, ""));
                tell(sender, "已添加条件: " + titleId + " ← " + type
                        + (perm.isBlank() ? (threshold > 0 ? " " + threshold : "") : " " + perm)
                        + "，ID=" + ruleId);
                return true;
            }
        } catch (Exception ex) {
            tell(sender, "<red>" + ex.getMessage());
            return true;
        }
        tell(sender, "用法: /gchat title rules [list|add <类型> <头衔> [阈值|权限]|remove <id>|reset]");
        return true;
    }

    private boolean shout(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) { tell(sender, "仅玩家"); return true; }
        if (args.length < 2) { tell(sender, "用法: /gchat shout <类型> <消息>"); return true; }
        tell(sender, plugin.megaphones().shout(player, args[0], String.join(" ", Arrays.copyOfRange(args, 1, args.length))));
        return true;
    }

    private boolean filter(CommandSender sender, String[] args) {
        if (!Perms.has(sender, "goodchat.filter")) { tell(sender, Lang.get().raw("msg.no-permission", "没有权限")); return true; }
        boolean enabled = plugin.settings().filterEnabled();
        String sub = args.length == 0 ? "list" : args[0].toLowerCase(Locale.ROOT);

        // 整系统关闭时：只允许看状态；增删/开关一律拒绝
        if (!enabled && !sub.equals("list") && !sub.equals("ls") && !sub.equals("status")) {
            tell(sender, "违禁词系统已关闭（config.yml → filter.enabled: false），无法使用");
            return true;
        }
        boolean changesConfiguration = switch (sub) {
            case "add", "remove", "del" -> true;
            case "clear" -> args.length < 2;
            case "op-strict", "opstrict", "op" -> args.length >= 2;
            default -> false;
        };
        if (changesConfiguration && plugin.wordFilter().configurationLocked()) {
            tell(sender, "违禁词配置已锁定（filter.fixed: true）");
            return true;
        }
        switch (sub) {
            case "list", "ls", "status" -> {
                tell(sender, "违禁词系统: " + (enabled ? "开" : "关")
                        + " · action=" + plugin.settings().filterAction()
                        + " · OP严格=" + (plugin.settings().filterOpStrict() ? "开" : "关"));
                java.util.List<String> words = plugin.storage().extraFilterWords();
                tell(sender, "库表词: " + words.size() + " 个"
                        + (words.isEmpty() ? "" : " → " + String.join("、", words)));
                tell(sender, "配置词: " + plugin.settings().filterWords().size()
                        + " 个（config.yml filter.words）");
                if (!enabled) {
                    tell(sender, "系统关闭时不拦截、不累计、不处置");
                    return true;
                }
                if (plugin.settings().filterViolationsEnabled()) {
                    tell(sender, "违规处置: 窗口 " + plugin.settings().filterViolationWindowSeconds() + "s 内第 "
                            + plugin.settings().filterViolationThreshold() + " 次 → /"
                            + plugin.settings().filterViolationCommand());
                } else {
                    tell(sender, "违规处置: 关（filter.violations.enabled: false）");
                }
                tell(sender, "用法: list|add <词>|remove <词>|clear|op-strict on|off|reset <玩家|all>");
            }
            case "add" -> {
                if (args.length < 2) { tell(sender, "用法: /gchat filter add <词>"); return true; }
                plugin.storage().addFilterWord(args[1]);
                tell(sender, "已添加违禁词: " + args[1]);
            }
            case "remove", "del" -> {
                if (args.length < 2) { tell(sender, "用法: /gchat filter remove <词>"); return true; }
                plugin.storage().removeFilterWord(args[1]);
                tell(sender, "已移除违禁词: " + args[1]);
            }
            case "clear" -> {
                if (args.length < 2) {
                    int removed = 0;
                    for (String word : new java.util.ArrayList<>(plugin.storage().extraFilterWords())) {
                        plugin.storage().removeFilterWord(word);
                        removed++;
                    }
                    tell(sender, "已清空库表违禁词: " + removed + " 个");
                } else {
                    plugin.violations().resetAll();
                    tell(sender, "已清空所有玩家的违规计数");
                }
            }
            case "op-strict", "opstrict", "op" -> {
                if (args.length < 2) {
                    tell(sender, "OP 禁止发违禁词: " + (plugin.settings().filterOpStrict() ? "开（OP 也会被过滤）" : "关（OP 可随便发）"));
                    tell(sender, "用法: /gchat filter op-strict on|off");
                    return true;
                }
                boolean on = args[1].equalsIgnoreCase("on") || args[1].equalsIgnoreCase("true")
                        || args[1].equals("开") || args[1].equals("1");
                plugin.settings().setFilterOpStrict(on);
                plugin.getConfig().set("filter.op-strict", on);
                plugin.saveConfig();
                tell(sender, "OP 禁止发违禁词: " + (on ? "开（OP 也会被过滤）" : "关（OP 可随便发）") + " · 已写入 config.yml");
            }
            case "reset" -> {
                if (args.length < 2) { tell(sender, "用法: /gchat filter reset <玩家|all>"); return true; }
                if (args[1].equalsIgnoreCase("all")) {
                    plugin.violations().resetAll();
                    tell(sender, "已清空所有玩家的违规计数");
                } else {
                    var target = Bukkit.getPlayerExact(args[1]);
                    if (target == null) { tell(sender, "玩家不在线"); return true; }
                    plugin.violations().reset(target.getUniqueId());
                    tell(sender, "已清空 " + target.getName() + " 的违规计数");
                }
            }
            default -> tell(sender, "用法: list|add <词>|remove <词>|clear|op-strict on|off|reset <玩家|all>");
        }
        return true;
    }

    private boolean bridge(CommandSender sender, String[] args) {
        if (!Perms.has(sender, "goodchat.bridge")) { tell(sender, Lang.get().raw("msg.no-permission", "没有权限")); return true; }
        String st = plugin.bridge() == null ? "off" : plugin.bridge().statusLine();
        tell(sender, "Bridge: " + st + " · server-id " + plugin.settings().serverId());
        if (args.length >= 1 && args[0].equalsIgnoreCase("restart")) {
            if (!Perms.has(sender, "goodchat.reload") && !Perms.has(sender, "goodchat.admin")) {
                tell(sender, Lang.get().raw("msg.no-permission", "没有权限"));
                return true;
            }
            if (plugin.bridge() != null) {
                plugin.bridge().restart();
                tell(sender, "Bridge 已重启: " + plugin.bridge().statusLine());
            }
        }
        return true;
    }

    private boolean security(CommandSender sender, String[] args) {
        if (plugin.securityLock() == null || !plugin.settings().securityLockEnabled()) {
            tell(sender, "security-lock 未开启");
            return true;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("status")) return plugin.securityLock().status(sender);
        if (args[0].equalsIgnoreCase("backend") || args[0].equalsIgnoreCase("后台")) {
            return plugin.securityLock().backendCommand(sender, Arrays.copyOfRange(args, 1, args.length));
        }
        tell(sender, "用法: /gchat security status|backend on|off <token>");
        return true;
    }

    private boolean nick(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) { tell(sender, "仅玩家"); return true; }
        try {
            plugin.nicknames().set(player, args.length == 0 ? "clear" : String.join(" ", args));
            tell(sender, "昵称: " + plugin.nicknames().display(player));
        } catch (Exception ex) { tell(sender, ex.getMessage()); }
        return true;
    }

    private boolean nickMode(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) { tell(sender, "仅玩家"); return true; }
        if (args.length != 2) {
            tell(sender, "用法：/gchat nickmode <场景> <nickname|original|default>");
            for (String context : NicknameService.CONTEXTS) {
                tell(sender, context + ": " + plugin.nicknames().mode(player, context));
            }
            return true;
        }
        String context = args[0].toLowerCase(Locale.ROOT);
        try {
            plugin.nicknames().setMode(player, context, args[1].toLowerCase(Locale.ROOT));
            tell(sender, context + ": " + plugin.nicknames().mode(player, context));
        } catch (IllegalArgumentException | IllegalStateException exception) {
            tell(sender, exception.getMessage());
        }
        return true;
    }

    private boolean history(CommandSender sender, String[] args) {
        if (!plugin.settings().historyEnabled()) { tell(sender, "历史未启用"); return true; }
        if (sender instanceof Player p && !Perms.has(p, "goodchat.menu.history")) {
            tell(sender, Lang.get().raw("msg.no-permission", "没有权限"));
            return true;
        }
        String channel = args.length >= 1 ? args[0] : (sender instanceof Player p ? plugin.channels().active(p) : "global");
        if (plugin.channels().get(channel) != null && plugin.channels().get(channel).isPrivate()
                && sender instanceof Player p && !plugin.channels().isSpying(p)
                && !Perms.has(p, "goodchat.mod.spy") && !Perms.has(p, "goodchat.admin")) {
            tell(sender, "私密频道历史需要权限或强看批准");
            return true;
        }
        if (sender instanceof Player viewer && plugin.runtime().isListenDenied(channel.toLowerCase(Locale.ROOT), viewer.getUniqueId())) {
            tell(sender, "该频道的收听已被管理员限制");
            return true;
        }
        for (Storage.HistoryRow row : plugin.storage().history(channel, plugin.settings().historyPerChannel())) {
            sender.sendMessage(Texts.style("<dark_gray>[" + channel + "] <gray>" + row.sender() + ": <white>" + row.message()));
        }
        return true;
    }

    private boolean report(CommandSender sender, String[] args) {
        if (args.length >= 1 && (args[0].equalsIgnoreCase("list") || args[0].equalsIgnoreCase("ls"))) {
            if (!Perms.has(sender, "goodchat.report.list")) {
                tell(sender, Lang.get().raw("msg.no-permission", "没有权限"));
                return true;
            }
            int limit = 10;
            if (args.length >= 2) {
                try {
                    limit = Math.max(1, Math.min(50, Integer.parseInt(args[1])));
                } catch (NumberFormatException ignored) {
                }
            }
            java.util.List<Storage.ReportRow> rows = plugin.storage().reports(limit);
            tell(sender, "最近举报 " + rows.size() + " 条 · 累计 " + plugin.storage().countReports() + " 条");
            if (rows.isEmpty()) {
                tell(sender, "还没有举报记录");
            }
            java.time.format.DateTimeFormatter fmt =
                    java.time.format.DateTimeFormatter.ofPattern("MM-dd HH:mm");
            for (Storage.ReportRow row : rows) {
                String time = java.time.LocalDateTime.ofInstant(
                                java.time.Instant.ofEpochMilli(row.time()), java.time.ZoneId.systemDefault())
                        .format(fmt);
                tell(sender, time + " " + row.reporter() + " → " + row.target() + " : " + row.reason()
                        + (row.server() == null || row.server().isBlank() ? "" : " [" + row.server() + "]"));
            }
            return true;
        }
        if (!(sender instanceof Player player)) { tell(sender, "仅玩家"); return true; }
        if (!Perms.has(player, "goodchat.menu.report")) { tell(sender, "没有举报权限"); return true; }
        if (args.length < 1) { tell(sender, "用法: /gchat report <玩家> [理由] · /gchat report list [数量]"); return true; }
        String reason = args.length >= 2 ? String.join(" ", Arrays.copyOfRange(args, 1, args.length)) : "无";
        plugin.reports().report(player, args[0], reason);
        return true;
    }

    private boolean reportLocal(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) return true;
        String target = args.length >= 1 ? args[0] : "?";
        String reason = args.length >= 2 ? String.join(" ", Arrays.copyOfRange(args, 1, args.length)) : "无";
        plugin.reports().local(player, target, reason);
        return true;
    }

    private boolean announce(CommandSender sender, String[] args) {
        if (!Perms.has(sender, "goodchat.announce")) { tell(sender, Lang.get().raw("msg.no-permission", "没有权限")); return true; }
        if (args.length < 2) { tell(sender, "用法: /gchat announce <频道> <消息>"); return true; }
        String channel = args[0].toLowerCase(Locale.ROOT);
        String msg = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
        Component c = Texts.style("<gold>[公告]</gold> <gray>[" + channel + "] <white>" + msg);
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (plugin.channels().canHear(p, channel, null)) {
                p.sendMessage(c);
            }
        }
        Bukkit.getConsoleSender().sendMessage(c);
        tell(sender, "已公告到 " + channel);
        return true;
    }

    private boolean broadcast(CommandSender sender, String[] args) {
        if (!Perms.has(sender, "goodchat.broadcast")) {
            tell(sender, Lang.get().raw("msg.no-permission", "没有权限"));
            return true;
        }
        if (args.length < 1) {
            tell(sender, "用法: /gchat broadcast [频道] <消息>");
            tell(sender, "定时任务在 config.yml → scheduled-messages；/gchat reload 重载");
            return true;
        }
        String channel = "";
        String msg;
        if (args.length >= 2 && plugin.channels().get(args[0]) != null) {
            channel = args[0];
            msg = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
        } else {
            msg = String.join(" ", args);
        }
        if (plugin.scheduled() != null) {
            plugin.scheduled().manual(sender, channel, msg);
        } else {
            tell(sender, "定时消息服务未启动");
        }
        return true;
    }

    private boolean spy(CommandSender sender, String[] args) {
        if (args.length >= 2 && args[0].equalsIgnoreCase("approve") && sender instanceof ConsoleCommandSender) {
            Player p = Bukkit.getPlayerExact(args[1]);
            if (p == null) { tell(sender, "玩家不在线"); return true; }
            plugin.channels().approveSpy(p.getUniqueId());
            tell(sender, "已批准 " + p.getName() + " 强看 " + plugin.settings().spySeconds() + "s");
            p.sendMessage(Texts.style("<green>控制台已批准私密频道强看"));
            return true;
        }
        if (!(sender instanceof Player player)) { tell(sender, "仅玩家可申请"); return true; }
        if (!Perms.has(player, "goodchat.mod.spy")) { tell(sender, Lang.get().raw("msg.no-permission", "没有权限")); return true; }
        try {
            plugin.channels().requestSpy(player);
            tell(sender, plugin.settings().spyRequiresConsole()
                    ? "已申请，等待控制台 /gchat spy approve " + player.getName()
                    : "已开启强看");
        } catch (Exception ex) { tell(sender, ex.getMessage()); }
        return true;
    }

    private boolean chatBan(CommandSender sender, String[] args) {
        if (args.length >= 2 && args[0].equalsIgnoreCase("approve") && sender instanceof ConsoleCommandSender) {
            try {
                plugin.channels().approveChatBan(UUID.fromString(args[1]));
                tell(sender, "已批准聊天封禁变更");
            } catch (Exception ex) { tell(sender, "用法: /gchat chatban approve <uuid>"); }
            return true;
        }
        if (!(sender instanceof Player staff) || !Perms.has(staff, "goodchat.mod.chatban")) {
            tell(sender, Lang.get().raw("msg.no-permission", "没有权限"));
            return true;
        }
        if (args.length < 2) { tell(sender, "用法: /gchat chatban <玩家> on|off"); return true; }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) { tell(sender, "玩家不在线"); return true; }
        boolean ban = args[1].equalsIgnoreCase("on") || args[1].equals("开");
        plugin.channels().requestChatBan(staff, target.getUniqueId(), ban);
        tell(sender, plugin.settings().muteChatRequiresConsole()
                ? "已申请，等待控制台批准"
                : (ban ? "已禁止对方聊天" : "已解除聊天封禁"));
        return true;
    }

    private boolean channelHear(CommandSender sender, String[] args) {
        if (!Perms.has(sender, "goodchat.mod.channelhear")) {
            tell(sender, "没有频道收听管理权限");
            return true;
        }
        if (args.length != 3 || !(args[0].equalsIgnoreCase("deny") || args[0].equalsIgnoreCase("allow"))) {
            tell(sender, "用法：/gchat channelhear <deny|allow> <玩家或UUID> <频道>");
            return true;
        }
        Settings.ChannelDef channel = plugin.channels().get(args[2]);
        UUID target = knownPlayerId(args[1]);
        if (channel == null || target == null) {
            tell(sender, "找不到频道或玩家");
            return true;
        }
        boolean denied = args[0].equalsIgnoreCase("deny");
        try {
            plugin.runtime().setListenDenied(channel.id(), target, denied);
            tell(sender, denied ? "已禁止收听 " + channel.id() : "已解除收听限制 " + channel.id());
        } catch (IllegalArgumentException exception) {
            tell(sender, exception.getMessage());
        }
        return true;
    }

    private static UUID knownPlayerId(String input) {
        try {
            return UUID.fromString(input);
        } catch (IllegalArgumentException ignored) {
            Player player = Bukkit.getPlayerExact(input);
            if (player != null) return player.getUniqueId();
            var offline = Bukkit.getOfflinePlayerIfCached(input);
            return offline == null ? null : offline.getUniqueId();
        }
    }

    private boolean channelBan(CommandSender sender, String[] args) {
        if (args.length >= 2 && args[0].equalsIgnoreCase("approve") && sender instanceof ConsoleCommandSender) {
            try {
                plugin.channels().approveChannelBan(UUID.fromString(args[1]));
                tell(sender, "已批准频道封禁");
            } catch (Exception ex) { tell(sender, "用法: /gchat channelban approve <uuid>"); }
            return true;
        }
        if (!(sender instanceof Player staff) || !Perms.has(staff, "goodchat.mod.channelban")) {
            tell(sender, Lang.get().raw("msg.no-permission", "没有权限"));
            return true;
        }
        if (args.length < 2) { tell(sender, "用法: /gchat channelban <玩家> <频道>"); return true; }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) { tell(sender, "玩家不在线"); return true; }
        plugin.channels().requestChannelBan(staff, args[1], target.getUniqueId());
        tell(sender, plugin.settings().channelBanRequiresConsole()
                ? "已申请，等待控制台 /gchat channelban approve " + target.getUniqueId()
                : "已频道封禁");
        return true;
    }

    private boolean level(CommandSender sender) {
        if (!(sender instanceof Player player)) { tell(sender, "仅玩家"); return true; }
        tell(sender, "发言数: " + plugin.levels().count(player));
        return true;
    }

    private boolean welcome(CommandSender sender, String[] args) {
        if (!Perms.has(sender, "goodchat.welcome")) {
            tell(sender, Lang.get().raw("msg.no-permission", "没有权限"));
            return true;
        }
        if (plugin.runtime() == null) {
            tell(sender, "运行时内容未加载");
            return true;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("list")) {
            tell(sender, plugin.settings().welcomeFixed()
                    ? "欢迎文本已锁定 (welcome.fixed: true)，只读配置"
                    : "欢迎文本可改（写入 runtime.yml）");
            int i = 1;
            for (String line : plugin.runtime().effectiveWelcomeLines()) {
                sender.sendMessage(Texts.style("<gray>#" + (i++) + " ").append(Texts.style(line)));
            }
            tell(sender, "用法: /gchat welcome list|add <行>|set <整行用 \\n 分隔>|clear|preview|reset");
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        try {
            switch (sub) {
                case "preview", "预览" -> {
                    if (!(sender instanceof Player p)) {
                        tell(sender, "预览请让玩家执行");
                        return true;
                    }
                    for (String line : plugin.runtime().effectiveWelcomeLines()) {
                        p.sendMessage(Texts.style(Texts.applyPapi(p, Texts.applyVars(line, Map.of(
                                "player", p.getName(),
                                "nickname", plugin.nicknames().display(p),
                                "server", plugin.settings().serverId(),
                                "channel", plugin.channels().active(p),
                                "uuid", p.getUniqueId().toString()
                        )))));
                    }
                }
                case "add" -> {
                    if (args.length < 2) { tell(sender, "用法: /gchat welcome add <MiniMessage>"); return true; }
                    plugin.runtime().addWelcomeLine(String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
                    tell(sender, "已追加一行欢迎文本");
                }
                case "set" -> {
                    if (args.length < 2) { tell(sender, "用法: /gchat welcome set <行1\\n行2>"); return true; }
                    String raw = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
                    List<String> lines = new ArrayList<>();
                    for (String part : raw.split("\\\\n|\\n")) {
                        if (!part.isBlank()) lines.add(part.trim());
                    }
                    plugin.runtime().setWelcomeLines(lines);
                    tell(sender, "已设置 " + lines.size() + " 行欢迎文本");
                }
                case "clear" -> {
                    plugin.runtime().clearWelcome();
                    tell(sender, "已清空欢迎文本");
                }
                case "reset" -> {
                    plugin.runtime().resetWelcomeToConfig();
                    tell(sender, "已恢复为 config.yml 中的欢迎文本");
                }
                default -> tell(sender, "未知: list|add|set|clear|preview|reset");
            }
        } catch (Exception ex) {
            tell(sender, ex.getMessage());
        }
        return true;
    }

    private static boolean isDisplayWord(String raw) {
        if (raw == null) return false;
        return switch (raw.toLowerCase(Locale.ROOT)) {
            case "chat", "title", "subtitle", "actionbar", "ab", "all",
                 "chat_title", "chat_subtitle", "chat_actionbar", "title_subtitle" -> true;
            default -> false;
        };
    }

    private boolean schedule(CommandSender sender, String[] args) {
        if (!Perms.has(sender, "goodchat.schedule")) {
            tell(sender, Lang.get().raw("msg.no-permission", "没有权限"));
            return true;
        }
        if (plugin.runtime() == null) {
            tell(sender, "运行时内容未加载");
            return true;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("list")) {
            tell(sender, plugin.settings().scheduledFixed()
                    ? "定时消息已锁定 (scheduled-messages.fixed: true)"
                    : "定时消息可改（写入 runtime.yml）");
            for (var m : plugin.runtime().effectiveScheduledMessages()) {
                String disp = m.display() == null || m.display().isBlank() ? "chat" : m.display();
                tell(sender, "#" + m.id() + " 每" + m.intervalSeconds() + "s · " + disp + " · "
                        + (m.lines().isEmpty() ? "" : m.lines().get(0)));
            }
            tell(sender, "用法: /gchat schedule list|add <秒> [显示方式] <内容>|remove <id>|preview <id>|reset");
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        try {
            switch (sub) {
                case "add" -> {
                    if (args.length < 3) { tell(sender, "用法: /gchat schedule add <间隔秒> [chat|title|subtitle|actionbar|all] <内容>"); return true; }
                    int sec = Integer.parseInt(args[1]);
                    int start = 2;
                    ScreenDisplay.Mode mode = ScreenDisplay.Mode.CHAT;
                    if (args.length >= 4 && isDisplayWord(args[2])) {
                        mode = ScreenDisplay.Mode.parse(args[2]);
                        start = 3;
                    }
                    String msg = String.join(" ", Arrays.copyOfRange(args, start, args.length));
                    plugin.runtime().addScheduledSimple("", sec, msg, mode.name().toLowerCase(Locale.ROOT));
                    tell(sender, "已添加定时消息，间隔 " + sec + "s · " + mode.label());
                }
                case "remove", "del" -> {
                    if (args.length < 2) { tell(sender, "用法: /gchat schedule remove <id>"); return true; }
                    plugin.runtime().removeScheduled(args[1]);
                    tell(sender, "已移除 " + args[1]);
                }
                case "preview", "预览" -> {
                    if (args.length < 2) { tell(sender, "用法: /gchat schedule preview <id>"); return true; }
                    for (var m : plugin.runtime().effectiveScheduledMessages()) {
                        if (m.id().equalsIgnoreCase(args[1])) {
                            for (String line : m.lines()) {
                                plugin.scheduled().broadcast(line, m.channel(), m.permission(), m.prefix(),
                                        ScreenDisplay.Mode.parse(m.display()));
                            }
                            tell(sender, "已预览广播 " + m.id());
                            return true;
                        }
                    }
                    tell(sender, "未找到 id");
                }
                case "reset" -> {
                    plugin.runtime().resetScheduledToConfig();
                    tell(sender, "已恢复为 config.yml 定时消息");
                }
                default -> tell(sender, "未知: list|add|remove|preview|reset");
            }
        } catch (Exception ex) {
            tell(sender, ex.getMessage());
        }
        return true;
    }

    private boolean reload(CommandSender sender) {
        if (!Perms.has(sender, "goodchat.reload")) { tell(sender, Lang.get().raw("msg.no-permission", "没有权限")); return true; }
        plugin.reloadAll();
        tell(sender, Lang.get().raw("msg.reloaded", "已重载 GoodChat")
                + " · Bridge " + (plugin.bridge() == null ? "off" : plugin.bridge().statusLine()));
        return true;
    }

    private void help(CommandSender sender) {
        sender.sendMessage(Texts.style("<gray>/gchat <white>界面 · channel · nick · history · report · shout"));
        sender.sendMessage(Texts.style("<gray>/msg /r · /channel speak|listen|join · /gchat announce|broadcast"));
        sender.sendMessage(Texts.style("<gray>管理: title grant · title rules · channelhear · filter · reload"));
        sender.sendMessage(Texts.style("<gray>权限可拆: goodchat.welcome / schedule / mod.* / channel.cross 等"));
        about(sender);
    }

    private void about(CommandSender sender) {
        sender.sendMessage(Texts.style(Lang.get().get("msg.about-title", "<gold><bold>GoodChat <white>v{0}",
                plugin.getDescription().getVersion())));
        sender.sendMessage(Texts.style(Lang.get().raw("msg.about-author",
                "<gray>作者: <white>爱玩电脑的小融融 (ycrrongos)")));
    }

    private static void tell(CommandSender sender, String message) {
        sender.sendMessage(Texts.style("<gray>" + message));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> out = new ArrayList<>();
            for (String s : SUBS) {
                if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(s);
            }
            return out;
        }
        if (args.length >= 2 && args[0].equalsIgnoreCase("nickmode")) {
            List<String> choices = args.length == 2 ? NicknameService.CONTEXTS
                    : args.length == 3 ? List.of("nickname", "original", "default") : List.of();
            String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
            return choices.stream().filter(choice -> choice.startsWith(prefix)).toList();
        }
        return List.of();
    }
}
