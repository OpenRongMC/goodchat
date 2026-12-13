package dev.rong.goodchat;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.Statistic;
import org.bukkit.entity.Player;

import java.util.Locale;
import java.util.Set;

/** 头衔自动获得：发言数 / 首次进服 / 权限 / 游戏时长。 */
public final class TitleRuleService {
    private final GoodChatPlugin plugin;
    private ScheduledTask tickTask;

    public TitleRuleService(GoodChatPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        if (!plugin.settings().titleRulesEnabled() && !plugin.settings().levelsEnabled()) {
            return;
        }
        // 每 60 秒检查权限/时长类规则（Folia 下按每个玩家所在 region 线程执行）
        tickTask = FoliaTasks.runGlobalTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                FoliaTasks.runEntity(plugin, p, () -> evaluate(p, false));
            }
        }, 20L * 60, 20L * 60);
    }

    public void stop() {
        FoliaTasks.cancel(tickTask);
        tickTask = null;
    }

    public void onJoin(Player player) {
        evaluate(player, true);
    }

    public void onChat(Player player) {
        if (plugin.settings().levelsEnabled() || plugin.settings().titleRulesEnabled()) {
            plugin.storage().addChatCount(player.getUniqueId(), 1);
        }
        evaluate(player, false);
    }

    public void evaluate(Player player, boolean isJoin) {
        if (player == null) return;
        int chat = plugin.storage().getChatCount(player.getUniqueId());
        long playMin = playtimeMinutes(player);
        Set<String> owned = plugin.storage().ownedTitles(player.getUniqueId());

        // 旧 levels.ranks 兼容
        if (plugin.settings().levelsEnabled()) {
            for (Settings.LevelRank rank : plugin.settings().levelRanks()) {
                if (chat >= rank.threshold()) {
                    grant(player, rank.titleId(), owned, null);
                }
            }
        }

        if (!plugin.settings().titleRulesEnabled()) return;
        var rules = plugin.runtime() != null
                ? plugin.runtime().effectiveTitleRules()
                : plugin.settings().titleRules();
        for (Settings.TitleRule rule : rules) {
            if (rule.titleId() == null || rule.titleId().isBlank()) continue;
            if (owned.contains(rule.titleId().toLowerCase(Locale.ROOT))) continue;
            String type = rule.type().toLowerCase(Locale.ROOT);
            boolean ok = switch (type) {
                case "first_join", "first-join" -> isJoin && !player.hasPlayedBefore();
                case "join" -> isJoin;
                case "chat_count", "chat", "messages" -> chat >= rule.threshold();
                case "group" -> plugin.settings().group(player).id().equalsIgnoreCase(rule.permission());
                case "permission", "perm" -> rule.permission() != null && !rule.permission().isBlank()
                        && Perms.has(player, rule.permission());
                case "playtime", "playtime_minutes", "playtime-minutes" -> playMin >= rule.threshold();
                case "player_kills" -> player.getStatistic(Statistic.PLAYER_KILLS) >= rule.threshold();
                case "mob_kills" -> player.getStatistic(Statistic.MOB_KILLS) >= rule.threshold();
                case "deaths" -> player.getStatistic(Statistic.DEATHS) >= rule.threshold();
                case "experience_level", "xp_level", "level", "player_level" -> player.getLevel() >= rule.threshold();
                case "world" -> rule.permission() != null && player.getWorld().getName().equalsIgnoreCase(rule.permission());
                default -> false;
            };
            if (ok) {
                grant(player, rule.titleId(), owned, rule.message());
            }
        }
    }

    private void grant(Player player, String titleId, Set<String> owned, String message) {
        String id = titleId.toLowerCase(Locale.ROOT);
        if (owned.contains(id)) return;
        // 头衔需存在于 builtins 或 DB
        boolean exists = plugin.settings().builtinTitles().containsKey(id)
                || plugin.storage().listTitles().containsKey(id);
        if (!exists) {
            // 仍授予 id，装备时 resolve 可能为空显示；允许先占位
            plugin.getLogger().fine("授予未登记头衔 id=" + id + " 给 " + player.getName());
        }
        plugin.storage().grantTitle(player.getUniqueId(), id);
        owned.add(id);
        if (plugin.settings().titleRulesNotify()) {
            if (message != null && !message.isBlank()) {
                player.sendMessage(Texts.style(Texts.applyVars(message, java.util.Map.of(
                        "player", player.getName(),
                        "title", id
                ))));
            } else {
                player.sendMessage(Texts.style(Lang.get().get("msg.title-auto",
                        "<gray>你获得了头衔: <yellow>{0}", id)));
            }
        }
    }

    private static long playtimeMinutes(Player player) {
        try {
            // PLAY_ONE_MINUTE：单位为 tick
            int ticks = player.getStatistic(Statistic.PLAY_ONE_MINUTE);
            return ticks / 20L / 60L;
        } catch (Throwable t) {
            return 0;
        }
    }
}
