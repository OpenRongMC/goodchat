package dev.rong.goodchat;

import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.cacheddata.CachedMetaData;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class TitleService {
    private final GoodChatPlugin plugin;

    public TitleService(GoodChatPlugin plugin) {
        this.plugin = plugin;
    }

    public Resolved resolve(Player player) {
        if (!plugin.settings().featureTitles()) {
            return new Resolved("", "");
        }
        for (String source : plugin.settings().titlePriority()) {
            Resolved r = switch (source.toLowerCase(Locale.ROOT)) {
                case "equipped" -> fromEquipped(player);
                case "luckperms" -> fromLuckPerms(player);
                case "placeholderapi", "papi" -> fromPapi(player);
                default -> null;
            };
            if (r != null && !r.display().isBlank()) {
                return r;
            }
        }
        return new Resolved("", "");
    }

    public void grant(java.util.UUID target, String titleId, boolean equip) {
        if (!plugin.settings().featureTitles()) throw new IllegalStateException("头衔功能未启用");
        String id = titleId.toLowerCase(Locale.ROOT);
        if (!plugin.settings().builtinTitles().containsKey(id) && !plugin.storage().listTitles().containsKey(id)) {
            throw new IllegalArgumentException("未知头衔: " + titleId);
        }
        List<String> equipped = new ArrayList<>(plugin.storage().getEquippedTitles(target));
        if (equip && !equipped.contains(id) && equipped.size() >= plugin.settings().maxEquippedTitles()) {
            throw new IllegalStateException("该玩家的头衔佩戴数量已达上限");
        }
        plugin.storage().grantTitle(target, id);
        if (equip && !equipped.contains(id)) {
            equipped.add(id);
            plugin.storage().setEquippedTitles(target, equipped);
        }
    }

    public String overheadText(Player player) {
        if (!plugin.settings().featureTitles()) return "";
        Resolved equipped = fromEquipped(player);
        return equipped == null ? "" : equipped.display();
    }

    private Resolved fromEquipped(Player player) {
        List<String> ids = plugin.storage().getEquippedTitles(player.getUniqueId());
        if (ids.isEmpty()) return null;
        StringBuilder display = new StringBuilder();
        StringBuilder hover = new StringBuilder();
        for (String id : ids) {
            Settings.TitleDef def = resolveDef(player, id);
            if (def == null) continue;
            display.append(def.display() == null ? "" : def.display());
            if (def.hover() != null && !def.hover().isBlank()) {
                if (hover.length() > 0) hover.append("\n");
                hover.append(def.hover());
            }
        }
        if (display.length() == 0) return null;
        return new Resolved(display.toString(), hover.toString());
    }

    public Settings.TitleDef resolveDef(Player player, String id) {
        if (id == null || id.isBlank()) return null;
        String key = id.toLowerCase(Locale.ROOT);
        Settings.TitleDef builtin = plugin.settings().builtinTitles().get(key);
        var row = plugin.storage().listTitles().get(key);
        boolean owned = plugin.storage().ownedTitles(player.getUniqueId()).contains(key);
        if (row != null) {
            String perm = row.permission() == null ? "" : row.permission();
            if (builtin == null && !owned && (perm.isBlank() || !Perms.has(player, perm))) return null;
            if (builtin != null && !builtin.permission().isBlank()) {
                if (!Perms.has(player, builtin.permission()) && !owned) return null;
            } else if (!perm.isBlank() && !Perms.has(player, perm) && !owned) {
                return null;
            }
            return new Settings.TitleDef(row.id(), row.display(), row.hover(), perm);
        }
        if (builtin != null) {
            if (!builtin.permission().isBlank() && !Perms.has(player, builtin.permission()) && !owned) {
                return null;
            }
            return builtin;
        }
        return null;
    }

    private Resolved fromLuckPerms(Player player) {
        if (!plugin.settings().luckpermsPrefix() && !plugin.settings().luckpermsSuffix()) {
            return null;
        }
        if (Bukkit.getPluginManager().getPlugin("LuckPerms") == null) {
            return null;
        }
        try {
            LuckPerms api = LuckPermsProvider.get();
            CachedMetaData meta = api.getPlayerAdapter(Player.class).getMetaData(player);
            String prefix = plugin.settings().luckpermsPrefix() ? nullToEmpty(meta.getPrefix()) : "";
            String suffix = plugin.settings().luckpermsSuffix() ? nullToEmpty(meta.getSuffix()) : "";
            String display = prefix + suffix;
            if (display.isBlank()) {
                return null;
            }
            return new Resolved(display, "<gray>LuckPerms");
        } catch (Throwable ignored) {
            return null;
        }
    }

    private Resolved fromPapi(Player player) {
        String prefix = Texts.applyPapi(player, plugin.settings().papiPrefix());
        String suffix = Texts.applyPapi(player, plugin.settings().papiSuffix());
        if (prefix == null) prefix = "";
        if (suffix == null) suffix = "";
        if (prefix.equals(plugin.settings().papiPrefix())) prefix = "";
        if (suffix.equals(plugin.settings().papiSuffix())) suffix = "";
        String display = prefix + suffix;
        if (display.isBlank()) return null;
        return new Resolved(display, "<gray>PlaceholderAPI");
    }

    public Map<String, Settings.TitleDef> available(Player player) {
        Map<String, Settings.TitleDef> out = new LinkedHashMap<>();
        for (Settings.TitleDef def : plugin.settings().builtinTitles().values()) {
            if (def.permission().isBlank() || Perms.has(player, def.permission())
                    || plugin.storage().ownedTitles(player.getUniqueId()).contains(def.id())) {
                out.put(def.id(), def);
            }
        }
        for (var row : plugin.storage().listTitles().values()) {
            boolean can = plugin.storage().ownedTitles(player.getUniqueId()).contains(row.id())
                    || Perms.has(player, "goodchat.admin")
                    || (row.permission() != null && !row.permission().isBlank() && Perms.has(player, row.permission()))
                    || out.containsKey(row.id());
            if (can) {
                // DB 覆盖同名内置的显示
                out.put(row.id(), new Settings.TitleDef(row.id(), row.display(), row.hover(),
                        row.permission() == null ? "" : row.permission()));
            }
        }
        return out;
    }

    public List<String> equipped(Player player) {
        return new ArrayList<>(plugin.storage().getEquippedTitles(player.getUniqueId()));
    }

    /** 佩戴（追加到末尾）；已在列表则移到末尾。超过上限抛错。 */
    public void equip(Player player, String titleId) {
        String id = titleId.toLowerCase(Locale.ROOT);
        if (!available(player).containsKey(id)) {
            throw new IllegalStateException("未拥有该头衔");
        }
        List<String> list = equipped(player);
        list.remove(id);
        int max = plugin.settings().maxEquippedTitles();
        if (list.size() >= max) {
            throw new IllegalStateException("最多同时佩戴 " + max + " 个头衔，请先卸下或调整顺序");
        }
        list.add(id);
        plugin.storage().setEquippedTitles(player.getUniqueId(), list);
    }

    /** 单独只戴这一个（替换全部） */
    public void equipOnly(Player player, String titleId) {
        String id = titleId.toLowerCase(Locale.ROOT);
        if (!available(player).containsKey(id)) {
            throw new IllegalStateException("未拥有该头衔");
        }
        plugin.storage().setEquippedTitles(player.getUniqueId(), List.of(id));
    }

    public void unequip(Player player, String titleId) {
        List<String> list = equipped(player);
        list.remove(titleId.toLowerCase(Locale.ROOT));
        plugin.storage().setEquippedTitles(player.getUniqueId(), list);
    }

    public void clear(Player player) {
        plugin.storage().setEquippedTitles(player.getUniqueId(), List.of());
    }

    /** 调整顺序：delta=-1 前移，+1 后移 */
    public void move(Player player, String titleId, int delta) {
        List<String> list = equipped(player);
        String id = titleId.toLowerCase(Locale.ROOT);
        int idx = list.indexOf(id);
        if (idx < 0) throw new IllegalStateException("未佩戴该头衔");
        int to = idx + delta;
        if (to < 0 || to >= list.size()) return;
        list.remove(idx);
        list.add(to, id);
        plugin.storage().setEquippedTitles(player.getUniqueId(), list);
    }

    public void setOrder(Player player, List<String> orderedIds) {
        List<String> clean = new ArrayList<>();
        for (String id : orderedIds) {
            String k = id.toLowerCase(Locale.ROOT);
            if (available(player).containsKey(k) && !clean.contains(k)) clean.add(k);
        }
        int max = plugin.settings().maxEquippedTitles();
        if (clean.size() > max) {
            clean = new ArrayList<>(clean.subList(0, max));
        }
        plugin.storage().setEquippedTitles(player.getUniqueId(), clean);
    }

    /** 编辑显示名/悬停（自定义头衔；内置需 admin 且写入 DB 覆盖层）。 */
    public void edit(Player editor, String titleId, String display, String hover) {
        String key = titleId.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_\\-]", "");
        if (key.isBlank()) throw new IllegalArgumentException("id 不合法");
        if (!Perms.has(editor, "goodchat.admin") && !Perms.has(editor, "goodchat.title.create")) {
            throw new IllegalStateException("没有权限");
        }
        String disp = display == null ? "" : display;
        if (disp.isBlank()) throw new IllegalArgumentException("显示名不能为空");
        String hov = hover == null ? "" : hover;
        if (plugin.settings().builtinTitles().containsKey(key)) {
            // 用 DB 覆盖层同名 id 存一份，resolve 时 DB 优先？当前 resolve 先 builtin。
            // 简化：admin 可改 builtin 的「副本」到 DB，available 用 DB 覆盖 display
            plugin.storage().upsertTitle(new dev.rong.goodchat.storage.Storage.TitleRow(key, disp, hov, ""));
        } else {
            var existing = plugin.storage().listTitles().get(key);
            String perm = existing == null ? "" : (existing.permission() == null ? "" : existing.permission());
            plugin.storage().upsertTitle(new dev.rong.goodchat.storage.Storage.TitleRow(key, disp, hov, perm));
        }
    }

    public String nextAutoId() {
        for (int i = 1; i < 10000; i++) {
            String key = "t" + i;
            if (!plugin.settings().builtinTitles().containsKey(key)
                    && !plugin.storage().listTitles().containsKey(key)) {
                return key;
            }
        }
        return "t" + System.currentTimeMillis();
    }

    public String createAndEquip(Player player, String id, String display, String hover) {
        String key = id == null ? "" : id.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_\\-]", "");
        if (key.isBlank()) key = nextAutoId();
        if (plugin.settings().builtinTitles().containsKey(key)
                && plugin.storage().listTitles().get(key) == null) {
            // 允许与内置同 id 仅当已有 DB 覆盖；否则拒绝
            throw new IllegalStateException("不能覆盖内置头衔 id，请留空自动编号");
        }
        String disp = display == null ? "" : display;
        if (disp.isBlank()) throw new IllegalArgumentException("显示名不能为空");
        plugin.storage().upsertTitle(new dev.rong.goodchat.storage.Storage.TitleRow(
                key, disp, hover == null ? "" : hover, ""));
        plugin.storage().grantTitle(player.getUniqueId(), key);
        equip(player, key);
        return key;
    }

    /** available 时 DB 覆盖同名 builtin 的显示 */
    public Map<String, Settings.TitleDef> availableWithOverrides(Player player) {
        Map<String, Settings.TitleDef> out = available(player);
        for (var row : plugin.storage().listTitles().values()) {
            if (out.containsKey(row.id()) || plugin.storage().ownedTitles(player.getUniqueId()).contains(row.id())
                    || Perms.has(player, "goodchat.admin")) {
                out.put(row.id(), new Settings.TitleDef(row.id(), row.display(), row.hover(),
                        row.permission() == null ? "" : row.permission()));
            }
        }
        return out;
    }

    private static String nullToEmpty(String v) {
        return v == null ? "" : v;
    }

    public record Resolved(String display, String hover) {}
}
