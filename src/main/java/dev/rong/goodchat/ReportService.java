package dev.rong.goodchat;

import dev.rong.goodchat.storage.Storage;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * 举报：无论命令模板指向本插件还是外部插件，都会先落库一条记录（/gchat report list 可查）。
 * 不捆绑任何插件：真正“处理”由 config.yml 的 report.command 决定。
 */
public final class ReportService {
    private final GoodChatPlugin plugin;

    public ReportService(GoodChatPlugin plugin) {
        this.plugin = plugin;
    }

    public void report(Player reporter, String target, String reason) {
        if (!plugin.settings().reportEnabled()) {
            reporter.sendMessage(Texts.style(Lang.get().raw("msg.report-off", "举报未启用")));
            return;
        }
        String tgt = target == null || target.isBlank() ? "?" : target.trim();
        String why = reason == null || reason.isBlank()
                ? Lang.get().raw("msg.report-no-reason", "未填写理由") : reason.trim();
        if (!record(reporter, tgt, why)) return;

        String cmd;
        if (tgt.equals("?") || tgt.isBlank()) {
            cmd = plugin.settings().reportCommandNoTarget()
                    .replace("%reason%", why)
                    .replace("%player%", reporter.getName());
        } else {
            cmd = plugin.settings().reportCommand()
                    .replace("%target%", tgt)
                    .replace("%reason%", why)
                    .replace("%player%", reporter.getName());
        }
        while (cmd.startsWith("/")) {
            cmd = cmd.substring(1);
        }
        String[] command = cmd.strip().split("\\s+", 3);
        if (command.length >= 2 && java.util.Set.of("gchat", "gc", "goodchat", "goodchat:goodchat",
                "goodchat:gchat", "goodchat:gc").contains(command[0].toLowerCase(java.util.Locale.ROOT))
                && command[1].equalsIgnoreCase("reportlocal")) {
            notifyLocal(reporter, tgt, why);
            return;
        }
        if (cmd.isBlank()) {
            reporter.sendMessage(Texts.style(Lang.get().raw("msg.report-ok", "已提交举报")));
            return;
        }
        boolean ok;
        try {
            ok = Bukkit.dispatchCommand(reporter, cmd);
        } catch (Throwable t) {
            ok = false;
            plugin.getLogger().warning("举报指令执行失败: " + t.getMessage());
        }
        if (!ok) {
            reporter.sendMessage(Texts.style(Lang.get().raw("msg.report-ok", "已提交举报"))
                    .append(Texts.style("<dark_gray> (已记录；外部指令未执行，检查 report.command / 权限)")));
        }
    }

    private boolean record(Player reporter, String target, String reason) {
        Player online = Bukkit.getPlayerExact(target);
        Storage.ReportRow row = new Storage.ReportRow(0L, System.currentTimeMillis(), plugin.settings().serverId(),
                reporter.getName(), reporter.getUniqueId().toString(), target,
                online == null ? "" : online.getUniqueId().toString(), reason);
        try {
            java.nio.file.Path file = plugin.getDataFolder().toPath().resolve("reports.jsonl");
            java.nio.file.Files.writeString(file, new com.google.gson.Gson().toJson(row) + "\n",
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        } catch (java.io.IOException exception) {
            plugin.getLogger().warning("举报未能写入 reports.jsonl: " + exception.getMessage());
            reporter.sendMessage(Texts.style("<red>举报保存失败，请联系管理员。"));
            return false;
        }
        plugin.storage().addReport(row);
        return true;
    }

    public void local(Player reporter, String target, String reason) {
        if (!plugin.settings().reportEnabled() || !Perms.has(reporter, "goodchat.menu.report")) {
            reporter.sendMessage(Texts.style("<red>举报未启用或无权限。"));
            return;
        }
        if (record(reporter, target, reason)) notifyLocal(reporter, target, reason);
    }

    private void notifyLocal(Player reporter, String target, String reason) {
        plugin.getLogger().warning("[举报] " + reporter.getName() + " -> " + target + " : " + reason);
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (Perms.has(p, "goodchat.admin")) {
                p.sendMessage(Texts.style("<red>[举报] <white>" + reporter.getName() + " <gray>→ <white>"
                        + target + "<gray>: " + reason));
            }
        }
        reporter.sendMessage(Texts.style(Lang.get().raw("msg.report-ok", "已提交举报")));
    }
}
