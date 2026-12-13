package dev.rong.goodchat;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Player editable profile and one-use console approval for staff inspection. */
public final class ProfileService {
    private final GoodChatPlugin plugin;
    private final File file;
    private final Map<UUID, Request> requests = new HashMap<>();
    private final Map<UUID, Request> approvals = new HashMap<>();

    public ProfileService(GoodChatPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "profiles.yml");
    }

    public String bio(UUID player) {
        return YamlConfiguration.loadConfiguration(file).getString(player + ".bio", "");
    }

    public void setBio(Player player, String raw) {
        String plain = Texts.plain(Texts.style(raw));
        if (plain.length() > 120) throw new IllegalArgumentException("个人介绍最多 120 字");
        if (plugin.wordFilter().check(player, plain).blocked()) throw new IllegalArgumentException("包含违禁词");
        YamlConfiguration data = YamlConfiguration.loadConfiguration(file);
        data.set(player.getUniqueId() + ".bio", plain.isBlank() ? null : plain);
        try { data.save(file); }
        catch (IOException ex) { throw new IllegalStateException("保存个人资料失败", ex); }
    }

    public void request(Player staff, UUID target) {
        requests.put(staff.getUniqueId(), new Request(target, System.currentTimeMillis() + 60_000L));
        plugin.getLogger().info("资料查询待批准: " + staff.getName() + " -> " + target
                + "；控制台执行 /gchat profile approve " + staff.getName());
    }

    public boolean approve(UUID staff) {
        Request request = requests.remove(staff);
        if (request == null || request.expiresAt < System.currentTimeMillis()) return false;
        approvals.put(staff, new Request(request.target, System.currentTimeMillis() + 60_000L));
        plugin.getLogger().info("控制台批准资料查询: " + staff + " -> " + request.target);
        Player player = Bukkit.getPlayer(staff);
        if (player != null) player.sendMessage(Texts.style("<green>资料查询已获控制台批准，请在 60 秒内再次执行原命令。"));
        return true;
    }

    public boolean consumeApproval(UUID staff, UUID target) {
        Request request = approvals.get(staff);
        if (request == null || !request.target.equals(target) || request.expiresAt < System.currentTimeMillis()) return false;
        approvals.remove(staff);
        plugin.getLogger().info("资料查询已使用: " + staff + " -> " + target);
        return true;
    }

    private record Request(UUID target, long expiresAt) {}
}
