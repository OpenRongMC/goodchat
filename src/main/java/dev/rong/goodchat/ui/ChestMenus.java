package dev.rong.goodchat.ui;

import dev.rong.goodchat.GoodChatPlugin;
import dev.rong.goodchat.Lang;
import dev.rong.goodchat.Perms;
import dev.rong.goodchat.PlayerMode;
import dev.rong.goodchat.Settings;
import dev.rong.goodchat.Texts;
import dev.rong.goodchat.UiMode;
import dev.rong.goodchat.storage.Storage;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class ChestMenus implements Listener {
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final Map<UUID, Pending> PENDING = new java.util.concurrent.ConcurrentHashMap<>();
    private static NamespacedKey muteKey() {
        return new NamespacedKey(GoodChatPlugin.get(), "mute_target");
    }
    private static NamespacedKey titleKey() {
        return new NamespacedKey(GoodChatPlugin.get(), "title_id");
    }
    private static NamespacedKey channelKey() {
        return new NamespacedKey(GoodChatPlugin.get(), "channel_id");
    }

    public static void requestNick(Player player) {
        PENDING.put(player.getUniqueId(), Pending.nick());
    }

    public static void home(Player player) {
        Lang lang = Lang.get();
        GoodChatPlugin plugin = GoodChatPlugin.get();
        boolean admin = Perms.has(player, "goodchat.admin");
        boolean complex = PlayerMode.complex(player) && Perms.canComplex(player);
        Inventory inv = Bukkit.createInventory(new HomeHolder(), 54, UiTheme.chestTitle(lang.raw("ui.home-title", "<gold>GoodChat"), 54));
        String active = plugin.channels().active(player);
        // 普通玩家可用
        if (Perms.has(player, "goodchat.menu.channels") || admin) {
            inv.setItem(10, item(Material.COMPASS, lang.get("ui.btn-channels", "<aqua>频道管理"),
                    List.of(
                            Texts.style(lang.get("ui.channel-active", "<white>主频道: {0}", active)),
                            Texts.style("<gray>听/发可自己开关；创建需权限")
                    )));
        }
        if (Perms.has(player, "goodchat.menu.titles") || admin) {
            List<String> eqs = plugin.titles().equipped(player);
            inv.setItem(12, item(Material.NAME_TAG, lang.raw("ui.btn-titles", "<gold>头衔"),
                    List.of(
                            Texts.style(lang.get("ui.title-equipped", "<gray>当前: {0}",
                                    eqs.isEmpty() ? "无" : String.join(" > ", eqs))),
                            Texts.style("<gray>可多戴；左键佩戴/卸下，Shift只戴一个")
                    )));
        }
        if (Perms.has(player, "goodchat.menu.shout") || admin) {
            inv.setItem(14, item(Material.NOTE_BLOCK, lang.raw("ui.btn-shout", "<yellow>大喇叭"),
                    List.of(Texts.style(lang.raw("ui.btn-shout-hint", "<gray>选择类型后在聊天输入内容")))));
        }
        if (plugin.settings().featureMute() && (Perms.has(player, "goodchat.menu.mute") || admin)) {
            inv.setItem(16, item(Material.BARRIER, lang.raw("ui.btn-mute", "<red>屏蔽列表"),
                    List.of(Texts.style(lang.get("ui.mute-count", "<gray>已屏蔽 {0} 人", plugin.mutes().list(player).size())))));
        }
        if (plugin.settings().nicknameEnabled()
                && (Perms.has(player, "goodchat.menu.nick") || Perms.has(player, plugin.settings().nicknamePerm()))) {
            inv.setItem(19, item(Material.PAPER, "<white>改昵称",
                    List.of(Texts.style("<gray>点击后聊天输入新昵称"))));
        }
        if (plugin.settings().historyEnabled() && (Perms.has(player, "goodchat.menu.history") || admin)) {
            inv.setItem(21, item(Material.BOOK, "<gray>聊天记录",
                    List.of(Texts.style("<gray>查看当前主频道最近消息"))));
        }
        if (plugin.settings().reportEnabled() && (Perms.has(player, "goodchat.menu.report") || admin)) {
            inv.setItem(23, item(Material.REDSTONE, "<red>举报",
                    List.of(Texts.style("<gray>/gchat report <玩家> [理由]"))));
        }
        if (Perms.has(player, "goodchat.friend")) {
            inv.setItem(25, item(Material.PLAYER_HEAD, "<aqua>好友",
                    List.of(Texts.style("<gray>管理好友和申请"))));
        }
        if (Perms.has(player, "goodchat.mail")) {
            inv.setItem(40, item(Material.BOOK, "<aqua>消息盒子",
                    List.of(Texts.style("<gray>未读 " + plugin.storage().unreadMail(player.getUniqueId()) + " 条"))));
        }
        inv.setItem(37, item(Material.WRITABLE_BOOK, "<aqua>个人资料",
                List.of(Texts.style("<gray>查看资料、编辑个人介绍"))));
        inv.setItem(39, item(Material.SPYGLASS, "<aqua>查看显示效果",
                List.of(Texts.style("<gray>预览聊天格式与头顶头衔"))));
        if (admin) inv.setItem(38, item(Material.COMMAND_BLOCK, "<red>用户组管理",
                List.of(Texts.style("<gray>查看组、指定玩家、修改权限"))));
        if (plugin.settings().mentionEnabled() && Perms.has(player, "goodchat.mention")) {
            inv.setItem(26, item(Material.PLAYER_HEAD, "<yellow>@ 玩家",
                    List.of(Texts.style("<gray>点开后聊天输入: 玩家名 内容"),
                            Texts.style("<gray>会自动发 <white>@玩家名"))));
        }
        if (Perms.has(player, "goodchat.menu.welcome") || Perms.has(player, "goodchat.welcome")) {
            inv.setItem(28, item(Material.WRITABLE_BOOK, "<green>欢迎文本",
                    List.of(Texts.style("<gray>/gchat welcome（fixed 锁定时不可改）"))));
        }
        if (Perms.has(player, "goodchat.menu.schedule") || Perms.has(player, "goodchat.schedule")) {
            inv.setItem(30, item(Material.CLOCK, "<green>定时消息",
                    List.of(Texts.style("<gray>/gchat schedule"))));
        }
        if (Perms.has(player, "goodchat.menu.filter") || Perms.has(player, "goodchat.filter")) {
            inv.setItem(32, item(Material.BARRIER, lang.raw("ui.btn-filter", "<light_purple>违禁词"),
                    List.of(Texts.style(lang.raw("ui.btn-filter-hint", "<gray>聊天输入: add 词 / remove 词")))));
        }
        if (Perms.has(player, "goodchat.bridge")) {
            String st = plugin.bridge() == null ? "off" : plugin.bridge().statusLine();
            inv.setItem(33, item(Material.ENDER_PEARL, "<dark_aqua>跨服桥",
                    List.of(Texts.style("<gray>状态: <white>" + st),
                            Texts.style("<gray>server-id: <yellow>" + plugin.settings().serverId()))));
        }
        if (Perms.canComplex(player)) {
            inv.setItem(34, item(complex ? Material.REDSTONE_TORCH : Material.TORCH,
                    complex ? PlayerMode.complexLabel() : PlayerMode.simpleLabel(),
                    List.of(Texts.style(lang.raw("ui.mode-toggle", "<gray>点击切换简易/复杂")))));
        }
        if (UiMode.canToggle(player)) {
            inv.setItem(49, item(Material.COMPARATOR, UiMode.switchLabel(UiMode.useDialog(player)), List.of()));
        }
        inv.setItem(45, item(Material.ARROW, lang.raw("ui.close", "<gray>关闭"), List.of()));
        inv.setItem(53, item(Material.OAK_SIGN, admin ? "<gold>身份: 管理" : "<gray>身份: 玩家",
                List.of(Texts.style(admin
                        ? "<gray>可用创建/欢迎/定时/过滤"
                        : "<gray>不可用: 创建频道/头衔、欢迎、定时、过滤"))));
        player.openInventory(inv);
    }

    public static void channels(Player player, int page) {
        Lang lang = Lang.get();
        GoodChatPlugin plugin = GoodChatPlugin.get();
        List<Settings.ChannelDef> list = new ArrayList<>(plugin.channels().all().values());
        int pages = Math.max(1, (list.size() + 44) / 45);
        int safe = Math.min(Math.max(0, page), pages - 1);
        Inventory inv = Bukkit.createInventory(new ChannelPage(safe), 54,
                UiTheme.chestTitle(lang.raw("ui.channels-title", "<aqua>频道"), 54));
        String active = plugin.channels().active(player);
        var listening = plugin.channels().listening(player);
        var speaking = plugin.channels().speaking(player);
        int start = safe * 45;
        for (int slot = 0; slot < 45 && start + slot < list.size(); slot++) {
            Settings.ChannelDef def = list.get(start + slot);
            boolean isActive = def.id().equals(active);
            boolean hear = listening.contains(def.id());
            boolean speak = speaking.contains(def.id());
            boolean can = Perms.has(player, def.permission());
            boolean needPass = plugin.channels().needsPasswordToJoin(player, def);
            List<Component> lore = new ArrayList<>();
            lore.add(Texts.style(def.display()));
            lore.add(Texts.style(isActive ? lang.raw("ui.mark-active", "<green>主频道") : "<dark_gray>-"));
            lore.add(Texts.style(speak ? "<yellow>发言中" : "<gray>未发言"));
            lore.add(Texts.style(hear ? lang.raw("ui.mark-listen", "<aqua>收听中") : lang.raw("ui.mark-silent", "<gray>未收听")));
            if (needPass) {
                lore.add(Texts.style("<gold>私密频道 · 左键输入密码加入"));
            } else {
                lore.add(Texts.style(lang.raw("ui.click-left-active", "<yellow>左键=设为主频道")));
                lore.add(Texts.style("<yellow>Shift+右键=切换多频道发言"));
                lore.add(Texts.style(lang.raw("ui.click-right-listen", "<yellow>右键=切换收听")));
            }
            if (plugin.channels().canManage(player, def.id())) {
                lore.add(Texts.style("<gold>你是创建者/管理员"));
            }
            if (plugin.channels().canDeleteBy(player, def.id())) {
                lore.add(Texts.style(lang.raw("ui.click-shift-del", "<red>Shift+左键=删除频道")));
            }
            Material mat = needPass ? Material.GOLD_NUGGET : (!can ? Material.GRAY_DYE : (isActive ? Material.LIME_DYE : (speak ? Material.ORANGE_DYE : (hear ? Material.LIGHT_BLUE_DYE : Material.WHITE_DYE))));
            ItemStack chItem = item(mat, "<white>" + def.id(), lore);
            chItem.editMeta(meta -> meta.getPersistentDataContainer().set(channelKey(), PersistentDataType.STRING, def.id()));
            inv.setItem(slot, chItem);
        }
        inv.setItem(45, item(Material.ARROW, lang.raw("ui.back", "<gray>返回"), List.of()));
        if (Perms.has(player, "goodchat.admin") || Perms.has(player, "goodchat.channel.create")) {
            inv.setItem(49, item(Material.EMERALD, lang.raw("ui.create-channel", "<green>创建频道"),
                    List.of(Texts.style(lang.raw("ui.create-channel-hint",
                            "<gray>聊天输入: <white>id 显示名</white> 或 <white>id</white>；取消=取消")))));
        }
        if (pages > 1) {
            inv.setItem(48, item(Material.ARROW, lang.raw("ui.prev-page", "<white>上一页"), List.of()));
            inv.setItem(50, item(Material.ARROW, lang.get("ui.next-page", "<white>下一页 {0}/{1}", safe + 1, pages), List.of()));
        }
        UiTheme.fillToolbar(inv, 45, 54);
        player.openInventory(inv);
    }

    public static void titles(Player player, int page) {
        Lang lang = Lang.get();
        GoodChatPlugin plugin = GoodChatPlugin.get();
        Map<String, Settings.TitleDef> avail = plugin.titles().available(player);
        List<String> ids = new ArrayList<>(avail.keySet());
        // admin: also show DB titles not owned for grant/create
        if (Perms.has(player, "goodchat.admin")) {
            for (String id : plugin.storage().listTitles().keySet()) {
                if (!ids.contains(id)) {
                    ids.add(id);
                }
            }
            for (String id : plugin.settings().builtinTitles().keySet()) {
                if (!ids.contains(id)) {
                    ids.add(id);
                }
            }
        }
        int pages = Math.max(1, (Math.max(1, ids.size()) + 44) / 45);
        int safe = Math.min(Math.max(0, page), pages - 1);
        Inventory inv = Bukkit.createInventory(new TitlePage(safe), 54,
                Texts.style(lang.raw("ui.titles-title", "<gold>头衔")));
        List<String> equipped = plugin.titles().equipped(player);
        int maxEq = plugin.settings().maxEquippedTitles();
        int start = safe * 45;
        for (int slot = 0; slot < 45 && start + slot < ids.size(); slot++) {
            String id = ids.get(start + slot);
            Settings.TitleDef def = avail.get(id);
            if (def == null) {
                def = plugin.settings().builtinTitles().get(id);
            }
            if (def == null) {
                Storage.TitleRow row = plugin.storage().listTitles().get(id);
                if (row != null) {
                    def = new Settings.TitleDef(row.id(), row.display(), row.hover(), row.permission());
                }
            }
            if (def == null) {
                continue;
            }
            int order = equipped.indexOf(id.toLowerCase(Locale.ROOT));
            boolean on = order >= 0;
            List<Component> lore = new ArrayList<>();
            lore.add(Texts.style(def.display()));
            if (def.hover() != null && !def.hover().isBlank()) {
                lore.add(Texts.style(def.hover()));
            }
            lore.add(Texts.style(on
                    ? "<green>已佩戴 · 第 " + (order + 1) + "/" + maxEq
                    : "<yellow>左键追加佩戴 (" + equipped.size() + "/" + maxEq + ")"));
            lore.add(Texts.style("<gray>Shift+左键=只戴这一个 · 右键=卸下该头衔"));
            ItemStack titleItem = item(on ? Material.GOLDEN_HELMET : Material.LEATHER_HELMET, "<white>" + id, lore);
            ItemMeta tm = titleItem.getItemMeta();
            tm.getPersistentDataContainer().set(titleKey(), PersistentDataType.STRING, id);
            titleItem.setItemMeta(tm);
            inv.setItem(slot, titleItem);
        }
        inv.setItem(45, item(Material.ARROW, lang.raw("ui.back", "<gray>返回"), List.of()));
        inv.setItem(47, item(Material.BARRIER, lang.raw("ui.clear-title", "<red>清除头衔"), List.of()));
        if (Perms.has(player, "goodchat.admin") || Perms.has(player, "goodchat.title.create")) {
            inv.setItem(49, item(Material.EMERALD, lang.raw("ui.create-title", "<green>创建头衔"),
                    List.of(Texts.style(lang.raw("ui.create-title-hint",
                            "<gray>聊天输入: <white>id 显示MiniMessage</white>；取消=取消")))));
        }
        if (Perms.has(player, "goodchat.title.rule") || Perms.has(player, "goodchat.title.create")) {
            inv.setItem(51, item(Material.NAME_TAG, "<aqua>获取条件",
                    List.of(Texts.style("<gray>聊天输入: <white>类型 头衔 [阈值] [权限]"),
                            Texts.style("<gray>类型: chat_count / playtime / permission / group / first_join / join"),
                            Texts.style("<gray>例: <white>chat_count vip 100"))));
        }
        if (Perms.has(player, "goodchat.title.grant")) {
            inv.setItem(52, item(Material.GOLDEN_HELMET, "<green>给他人戴头衔",
                    List.of(Texts.style("<gray>聊天输入: 玩家原名 头衔ID"))));
        }
        if (pages > 1) {
            inv.setItem(48, item(Material.ARROW, lang.raw("ui.prev-page", "<white>上一页"), List.of()));
            inv.setItem(50, item(Material.ARROW, lang.get("ui.next-page", "<white>下一页 {0}/{1}", safe + 1, pages), List.of()));
        }
        UiTheme.fillToolbar(inv, 45, 54);
        player.openInventory(inv);
    }

    public static void shouts(Player player) {
        Lang lang = Lang.get();
        GoodChatPlugin plugin = GoodChatPlugin.get();
        Inventory inv = Bukkit.createInventory(new ShoutPage(), 27,
                Texts.style(lang.raw("ui.shout-title", "<yellow>大喇叭")));
        int slot = 0;
        for (Settings.MegaphoneDef def : plugin.settings().megaphones().values()) {
            if (slot >= 18) {
                break;
            }
            boolean can = Perms.has(player, def.permission());
            inv.setItem(slot++, item(can ? Material.NOTE_BLOCK : Material.GRAY_DYE, def.display(),
                    List.of(
                            Texts.style("<gray>id: " + def.id()),
                            Texts.style(lang.get("ui.shout-cd", "<gray>冷却 {0}s", def.cooldown())),
                            Texts.style(can ? lang.raw("ui.shout-click", "<yellow>点击后在聊天输入内容") : lang.raw("msg.no-permission", "没有权限"))
                    )));
        }
        inv.setItem(22, item(Material.ARROW, lang.raw("ui.back", "<gray>返回"), List.of()));
        player.openInventory(inv);
    }

    public static void mutes(Player player) {
        Lang lang = Lang.get();
        GoodChatPlugin plugin = GoodChatPlugin.get();
        Inventory inv = Bukkit.createInventory(new MutePage(), 54,
                Texts.style(lang.raw("ui.mute-title", "<red>屏蔽")));
        int slot = 0;
        for (UUID id : plugin.mutes().list(player)) {
            if (slot >= 45) {
                break;
            }
            Player online = Bukkit.getPlayer(id);
            String name = online != null ? online.getName() : Bukkit.getOfflinePlayer(id).getName();
            if (name == null || name.isBlank()) {
                name = id.toString();
            }
            ItemStack stack = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta) stack.getItemMeta();
            meta.displayName(Texts.style("<white>" + name));
            meta.lore(List.of(Texts.style(lang.raw("ui.unmute-click", "<yellow>点击取消屏蔽"))));
            meta.setOwningPlayer(Bukkit.getOfflinePlayer(id));
            meta.getPersistentDataContainer().set(muteKey(), PersistentDataType.STRING, id.toString());
            stack.setItemMeta(meta);
            inv.setItem(slot++, stack);
        }
        inv.setItem(45, item(Material.ARROW, lang.raw("ui.back", "<gray>返回"), List.of()));
        inv.setItem(49, item(Material.NAME_TAG, lang.raw("ui.mute-add", "<yellow>屏蔽玩家"),
                List.of(Texts.style(lang.raw("ui.mute-add-hint", "<gray>聊天输入玩家名；取消=取消")))));
        player.openInventory(inv);
    }

    private static ItemStack item(Material material, String name, List<Component> lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Texts.style(name).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
        meta.lore(lore);
        stack.setItemMeta(meta);
        return stack;
    }

    private static String nullTo(String v, String d) {
        return v == null || v.isBlank() ? d : v;
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof GcHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        PENDING.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onChat(AsyncChatEvent event) {
        Pending pending = PENDING.remove(event.getPlayer().getUniqueId());
        if (pending == null) {
            return;
        }
        event.setCancelled(true);
        String text = PLAIN.serialize(event.message()).trim();
        Player player = event.getPlayer();
        dev.rong.goodchat.FoliaTasks.runEntity(GoodChatPlugin.get(), player, () -> applyPending(player, pending, text));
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
            case "player_kills", "pvp", "击杀玩家" -> "player_kills";
            case "mob_kills", "mobs", "击杀生物" -> "mob_kills";
            case "deaths", "death", "死亡" -> "deaths";
            case "experience_level", "xp_level", "level", "player_level", "等级" -> "experience_level";
            case "world", "世界" -> "world";
            default -> null;
        };
    }

    private static void applyPending(Player player, Pending pending, String text) {
        Lang lang = Lang.get();
        GoodChatPlugin plugin = GoodChatPlugin.get();
        if (text.equalsIgnoreCase("取消") || text.equalsIgnoreCase("cancel")) {
            player.sendMessage(Texts.style(lang.raw("msg.cancelled", "<gray>已取消")));
            home(player);
            return;
        }
        switch (pending.kind) {
            case CREATE_CHANNEL -> {
                if (!Perms.has(player, "goodchat.admin") && !Perms.has(player, "goodchat.channel.create")) {
                    return;
                }
                // id [display...] [--private] [--cross] [--pass=密码]
                String[] parts = text.split("\\s+");
                if (parts.length < 1) {
                    player.sendMessage(Texts.style(lang.raw("ui.create-channel-hint",
                            "<gray>聊天: id 显示名 [--private] [--cross] [--pass=密码]")));
                    PENDING.put(player.getUniqueId(), pending);
                    return;
                }
                boolean priv = false;
                boolean cross = false;
                String pass = "";
                StringBuilder disp = new StringBuilder();
                for (int i = 1; i < parts.length; i++) {
                    if (parts[i].equalsIgnoreCase("--private")) priv = true;
                    else if (parts[i].equalsIgnoreCase("--cross")) cross = true;
                    else if (parts[i].toLowerCase(Locale.ROOT).startsWith("--pass=")) pass = parts[i].substring(7);
                    else {
                        if (disp.length() > 0) disp.append(' ');
                        disp.append(parts[i]);
                    }
                }
                try {
                    String used = plugin.channels().create(player, parts[0], disp.length() == 0 ? parts[0] : disp.toString(), cross, priv, pass);
                    player.sendMessage(Texts.style(lang.get("msg.channel-created", "已创建频道 {0}", used)));
                    if (cross) {
                        player.sendMessage(Texts.style("<aqua>已开启跨服"));
                    }
                } catch (Exception ex) {
                    player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                }
                channels(player, 0);
            }
            case CHANNEL_PASSWORD -> {
                try {
                    plugin.channels().joinWithPassword(player, pending.id, text);
                    player.sendMessage(Texts.style(lang.get("msg.channel-set", "主频道: {0}", pending.id)));
                } catch (Exception ex) {
                    player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                }
                channels(player, 0);
            }
            case CREATE_TITLE -> {
                if (!Perms.has(player, "goodchat.admin") && !Perms.has(player, "goodchat.title.create")) {
                    return;
                }
                // 格式: [id] 显示名…   id 可省略（自动 t1）；显示名可中文彩色
                String id;
                String display;
                String[] parts = text.split("\\s+", 2);
                if (parts.length >= 2 && parts[0].matches("(?i)[a-z0-9_\\-]{1,32}")) {
                    id = parts[0].toLowerCase(Locale.ROOT);
                    display = parts[1];
                } else {
                    id = "";
                    display = text;
                }
                if (display.isBlank()) {
                    player.sendMessage(Texts.style(lang.raw("ui.create-title-hint",
                            "<gray>聊天输入: <white>显示名</white> 或 <white>id 显示名</white>（id 可空自动编号）")));
                    PENDING.put(player.getUniqueId(), pending);
                    return;
                }
                if (!display.contains("<") && !display.contains("&")) {
                    display = "<gold>[" + display + "]</gold> ";
                }
                try {
                    String used = plugin.titles().createAndEquip(player, id, display, "");
                    player.sendMessage(Texts.style(lang.get("msg.title-created", "已创建头衔 {0}", used)));
                    player.sendMessage(Texts.style("<gray>预览: ").append(Texts.style(display)).append(Texts.style("<white>" + player.getName())));
                } catch (Exception ex) {
                    player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                }
                titles(player, 0);
            }
            case MUTE_ADD -> {
                Player target = Bukkit.getPlayerExact(text);
                if (target == null) {
                    player.sendMessage(Texts.style(lang.raw("msg.player-offline", "玩家不在线")));
                    mutes(player);
                    return;
                }
                try {
                    plugin.mutes().mute(player, target.getUniqueId());
                    player.sendMessage(Texts.style(lang.get("msg.muted", "已屏蔽 {0}", target.getName())));
                } catch (Exception ex) {
                    player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                }
                mutes(player);
            }
            case REPORT -> {
                String[] parts = text.split("\\s+", 2);
                if (Perms.has(player, "goodchat.menu.report")) {
                    String reason = parts.length == 2 ? parts[1] : "";
                    if (parts[0].equalsIgnoreCase(player.getName())) {
                        confirmSelfReport(player, reason);
                        return;
                    }
                    plugin.reports().report(player, parts[0], reason);
                }
                home(player);
            }
            case FRIEND -> {
                player.performCommand("friend " + pending.id + " " + text);
                friends(player);
            }
            case MAIL -> {
                String[] parts = text.split("\\s+", 2);
                if (parts.length == 2) player.performCommand("mail send " + parts[0] + " " + parts[1]);
                else player.sendMessage(Texts.style("<red>请输入：玩家名 消息内容"));
                mail(player);
            }
            case SHOUT -> {
                player.sendMessage(Texts.style("<gray>" + plugin.megaphones().shout(player, pending.id, text)));
                home(player);
            }
            case FILTER -> {
                if (!Perms.has(player, "goodchat.filter")) {
                    return;
                }
                if (!plugin.settings().filterEnabled()) {
                    player.sendMessage(Texts.style("<red>违禁词系统已关闭（filter.enabled: false）"));
                    home(player);
                    return;
                }
                String[] parts = text.split("\\s+", 2);
                String head = parts[0].toLowerCase(Locale.ROOT);
                if (plugin.wordFilter().configurationLocked()
                        && List.of("add", "remove", "del", "op-strict", "opstrict").contains(head)) {
                    player.sendMessage(Texts.style("<red>违禁词配置已锁定（filter.fixed: true）"));
                    home(player);
                    return;
                }
                switch (head) {
                    case "add" -> {
                        if (parts.length >= 2) {
                            plugin.storage().addFilterWord(parts[1]);
                            player.sendMessage(Texts.style("已添加: " + parts[1]));
                        } else {
                            player.sendMessage(Texts.style("<gray>用法: add 词"));
                            PENDING.put(player.getUniqueId(), pending);
                            return;
                        }
                    }
                    case "remove", "del" -> {
                        if (parts.length >= 2) {
                            plugin.storage().removeFilterWord(parts[1]);
                            player.sendMessage(Texts.style("已移除: " + parts[1]));
                        } else {
                            player.sendMessage(Texts.style("<gray>用法: remove 词"));
                            PENDING.put(player.getUniqueId(), pending);
                            return;
                        }
                    }
                    case "op-strict", "opstrict" -> {
                        if (parts.length < 2) {
                            player.sendMessage(Texts.style("<gray>用法: op-strict on|off（当前: "
                                    + (plugin.settings().filterOpStrict() ? "开" : "关") + "）"));
                            PENDING.put(player.getUniqueId(), pending);
                            return;
                        }
                        boolean on = parts[1].trim().equalsIgnoreCase("on") || parts[1].trim().equals("开");
                        plugin.settings().setFilterOpStrict(on);
                        plugin.getConfig().set("filter.op-strict", on);
                        plugin.saveConfig();
                        player.sendMessage(Texts.style(on ? "<green>OP 禁止发违禁词: 开" : "<yellow>OP 禁止发违禁词: 关"));
                    }
                    case "list" -> player.sendMessage(Texts.style("<gray>库表词: <white>"
                            + String.join("、", plugin.storage().extraFilterWords())));
                    case "reset" -> {
                        plugin.violations().reset(player.getUniqueId());
                        player.sendMessage(Texts.style("<gray>已清空你的违规计数"));
                    }
                    default -> {
                        player.sendMessage(Texts.style("<gray>可用: add 词 / remove 词 / list / op-strict on|off / reset"));
                        PENDING.put(player.getUniqueId(), pending);
                        return;
                    }
                }
                home(player);
            }
            case MENTION -> {
                if (!plugin.settings().mentionEnabled() || !Perms.has(player, "goodchat.mention")) {
                    player.sendMessage(Texts.style("<red>@ 不可用"));
                    home(player);
                    return;
                }
                String[] parts = text.split("\\s+", 2);
                if (parts.length < 2 || parts[1].isBlank()) {
                    player.sendMessage(Texts.style("<yellow>格式: 玩家名 内容"));
                    PENDING.put(player.getUniqueId(), pending);
                    return;
                }
                Player target = Bukkit.getPlayerExact(parts[0]);
                if (target == null) {
                    player.sendMessage(Texts.style("<red>玩家不在线: " + parts[0]));
                    PENDING.put(player.getUniqueId(), pending);
                    return;
                }
                if (!plugin.mentions().canMention(player, target)) {
                    player.sendMessage(Texts.style("<red>此玩家不在可 @ 名单内"));
                    PENDING.put(player.getUniqueId(), pending);
                    return;
                }
                if (plugin.pipeline().handle(player, "@" + target.getName() + " " + parts[1])) {
                    player.sendMessage(Texts.style("<gray>已 @ <yellow>" + target.getName()));
                }
                home(player);
            }
            case TITLE_RULE -> {
                if (!Perms.has(player, "goodchat.title.rule") && !Perms.has(player, "goodchat.title.create")) {
                    return;
                }
                if (plugin.runtime() == null) {
                    player.sendMessage(Texts.style("<red>运行时内容未加载"));
                    home(player);
                    return;
                }
                if (!plugin.runtime().canEditTitleRules()) {
                    player.sendMessage(Texts.style("<red>获取条件已锁定（title-rules.fixed: true）"));
                    home(player);
                    return;
                }
                String[] parts = text.split("\\s+");
                if (parts.length < 2) {
                    player.sendMessage(Texts.style("<aqua>格式: <white>类型 头衔 [阈值] [权限]"));
                    PENDING.put(player.getUniqueId(), pending);
                    return;
                }
                String type = normalizeRuleType(parts[0]);
                if (type == null) {
                    player.sendMessage(Texts.style("<red>未知类型，可用: chat_count / playtime / level / permission / group / first_join / join"));
                    PENDING.put(player.getUniqueId(), pending);
                    return;
                }
                String titleId = parts[1].toLowerCase(Locale.ROOT);
                int threshold = 0;
                String perm = "";
                if ("permission".equals(type) || "group".equals(type)) {
                    if (parts.length < 3 || parts[2].isBlank()) {
                        player.sendMessage(Texts.style("<red>请填写权限节点或组 ID"));
                        PENDING.put(player.getUniqueId(), pending);
                        return;
                    }
                    perm = parts[2];
                } else if ("experience_level".equals(type) && parts.length < 3) {
                    player.sendMessage(Texts.style("<red>等级条件必须填写阈值"));
                    PENDING.put(player.getUniqueId(), pending);
                    return;
                } else if (parts.length >= 3) {
                    try {
                        threshold = Math.max(1, Integer.parseInt(parts[2]));
                    } catch (NumberFormatException ex) {
                        player.sendMessage(Texts.style("<red>阈值要填数字"));
                        PENDING.put(player.getUniqueId(), pending);
                        return;
                    }
                }
                try {
                    String id = "ui-" + type + "-" + titleId;
                    plugin.runtime().addTitleRule(new Settings.TitleRule(id, type, titleId, threshold, perm, ""));
                    player.sendMessage(Texts.style("<green>已添加获取条件: <yellow>" + titleId + " <gray>← " + type
                            + (("permission".equals(type) || "group".equals(type)) ? " " + perm : (threshold > 0 ? " " + threshold : ""))));
                } catch (Exception ex) {
                    player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                }
                titles(player, 0);
            }
            case NICK -> {
                try {
                    plugin.nicknames().set(player, text);
                    player.sendMessage(Texts.style(lang.get("msg.nick-set", "昵称已设为 {0}", text)));
                } catch (Exception ex) {
                    player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                }
                home(player);
            }
            case PROFILE_BIO -> {
                try { plugin.profiles().setBio(player, text); }
                catch (Exception ex) { player.sendMessage(Texts.style("<red>" + ex.getMessage())); }
                home(player);
            }
            case TITLE_GRANT -> {
                String[] parts = text.trim().split("\\s+");
                if (parts.length != 2 || !parts[0].matches("[A-Za-z0-9_]{3,16}")
                        || !parts[1].matches("[a-zA-Z0-9_-]{1,64}")) {
                    player.sendMessage(Texts.style("<red>格式: 玩家原名 头衔ID"));
                    PENDING.put(player.getUniqueId(), pending);
                    return;
                }
                Bukkit.dispatchCommand(player, "gchat title overhead " + parts[0] + " " + parts[1]);
                titles(player, 0);
            }
            default -> home(player);
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        InventoryHolder holder = event.getInventory().getHolder();
        if (!(holder instanceof GcHolder)) {
            return;
        }
        event.setCancelled(true);
        if (event.getClickedInventory() != event.getView().getTopInventory()) {
            return;
        }
        GoodChatPlugin plugin = GoodChatPlugin.get();
        Lang lang = Lang.get();
        int slot = event.getRawSlot();

        if (holder instanceof SelfReportPage selfReport) {
            if (slot == 11 && plugin.settings().reportEnabled() && Perms.has(player, "goodchat.menu.report")) {
                plugin.reports().report(player, player.getName(), selfReport.reason);
                home(player);
            } else if (slot == 15) {
                home(player);
            }
            return;
        }
        if (holder instanceof FriendPage) {
            String action = switch (slot) {
                case 10 -> "add"; case 12 -> "accept"; case 14 -> "deny"; case 16 -> "remove";
                default -> null;
            };
            if (action != null) {
                player.closeInventory();
                PENDING.put(player.getUniqueId(), new Pending(Pending.Kind.FRIEND, action));
                player.sendMessage(Texts.style("<yellow>输入玩家名，或发送 取消"));
            } else if (slot == 22) home(player);
            return;
        }
        if (holder instanceof MailPage page) {
            if (slot < page.ids.size()) {
                player.performCommand("mail read " + page.ids.get(slot));
                mail(player);
            } else if (slot == 22 && player.isOp()) {
                player.closeInventory();
                PENDING.put(player.getUniqueId(), new Pending(Pending.Kind.MAIL, ""));
                player.sendMessage(Texts.style("<yellow>输入：玩家名 消息内容。发送 取消 返回"));
            } else if (slot == 26) home(player);
            return;
        }
        if (holder instanceof HomeHolder) {
            switch (slot) {
                case 10 -> channels(player, 0);
                case 12 -> titles(player, 0);
                case 14 -> shouts(player);
                case 16 -> {
                    if (plugin.settings().featureMute()) mutes(player);
                }
                case 19 -> {
                    player.closeInventory();
                    requestNick(player);
                    player.sendMessage(Texts.style("<yellow>在聊天输入新昵称，或发送 取消"));
                }
                case 21 -> {
                    String ch = plugin.channels().active(player);
                    if (plugin.runtime() != null && plugin.runtime().isListenDenied(ch, player.getUniqueId())) {
                        player.sendMessage(Texts.style("<red>该频道的收听已被管理员限制"));
                        return;
                    }
                    var rows = plugin.storage().history(ch, 10);
                    player.closeInventory();
                    player.sendMessage(Texts.style("<aqua>频道 <white>" + ch + " <aqua>最近记录:"));
                    for (var r : rows) {
                        player.sendMessage(Texts.style("<dark_gray>" + r.sender() + ": <white>" + r.message()));
                    }
                }
                case 23 -> {
                    player.closeInventory();
                    if (!plugin.settings().reportEnabled() || !Perms.has(player, "goodchat.menu.report")) return;
                    PENDING.put(player.getUniqueId(), new Pending(Pending.Kind.REPORT, ""));
                    player.sendMessage(Texts.style("<yellow>在聊天输入：被举报者 理由。输入「取消」返回。"));
                }
                case 25 -> { if (Perms.has(player, "goodchat.friend")) friends(player); }
                case 40 -> { if (Perms.has(player, "goodchat.mail")) mail(player); }
                case 37 -> {
                    player.closeInventory();
                    player.sendMessage(Texts.style("<aqua>资料 <white>" + player.getName()
                            + " <gray>· 组 " + plugin.settings().group(player).id()
                            + " <gray>· 介绍 " + plugin.profiles().bio(player.getUniqueId())));
                    PENDING.put(player.getUniqueId(), new Pending(Pending.Kind.PROFILE_BIO, ""));
                    player.sendMessage(Texts.style("<yellow>聊天输入新介绍，输入 取消 返回"));
                }
                case 38 -> {
                    if (Perms.has(player, "goodchat.admin")) {
                        player.closeInventory();
                        Bukkit.dispatchCommand(player, "gchat group list");
                    }
                }
                case 39 -> player.performCommand("gchat preview");
                case 26 -> {
                    if (plugin.settings().mentionEnabled() && Perms.has(player, "goodchat.mention")) {
                        player.closeInventory();
                        PENDING.put(player.getUniqueId(), Pending.mention());
                        player.sendMessage(Texts.style("<yellow>在聊天输入: 玩家名 内容（发送 取消 退出）"));
                    }
                }
                case 28 -> {
                    if (Perms.has(player, "goodchat.menu.welcome") || Perms.has(player, "goodchat.welcome")) {
                        player.closeInventory();
                        player.sendMessage(Texts.style("<yellow>/gchat welcome list|add|set|preview|reset"));
                    }
                }
                case 30 -> {
                    if (Perms.has(player, "goodchat.menu.schedule") || Perms.has(player, "goodchat.schedule")) {
                        player.closeInventory();
                        player.sendMessage(Texts.style("<yellow>/gchat schedule list|add|remove|preview|reset"));
                    }
                }
                case 32 -> {
                    if (Perms.has(player, "goodchat.menu.filter") || Perms.has(player, "goodchat.filter")) {
                        player.closeInventory();
                        PENDING.put(player.getUniqueId(), Pending.filter());
                        player.sendMessage(Texts.style(lang.raw("ui.btn-filter-hint", "<gray>聊天输入: add 词 / remove 词")));
                    }
                }
                case 33 -> {
                    if (Perms.has(player, "goodchat.bridge")) {
                        String st = plugin.bridge() == null ? "off" : plugin.bridge().statusLine();
                        player.sendMessage(Texts.style("<aqua>Bridge: <white>" + st
                                + " <gray>· server-id <yellow>" + plugin.settings().serverId()));
                    }
                }
                case 34 -> {
                    if (Perms.canComplex(player)) {
                        PlayerMode.toggle(player);
                        home(player);
                    }
                }
                case 49 -> {
                    if (UiMode.canToggle(player)) {
                        UiMode.toggle(player);
                        Menus.open(player);
                    }
                }
                case 45 -> player.closeInventory();
                default -> {
                }
            }
            return;
        }

        if (holder instanceof ChannelPage page) {
            if (slot == 45) {
                home(player);
                return;
            }
            if (slot == 49 && (Perms.has(player, "goodchat.admin") || Perms.has(player, "goodchat.channel.create"))) {
                player.closeInventory();
                PENDING.put(player.getUniqueId(), Pending.createChannel());
                player.sendMessage(Texts.style(lang.raw("ui.create-channel-hint",
                        "<gray>聊天: <white>id 显示名 [--private] [--cross] [--pass=密码]</white>")));
                return;
            }
            if (slot == 48) {
                channels(player, page.page - 1);
                return;
            }
            if (slot == 50) {
                channels(player, page.page + 1);
                return;
            }
            if (slot < 0 || slot >= 45) {
                return;
            }
            ItemStack clickedItem = event.getCurrentItem();
            if (clickedItem == null || !clickedItem.hasItemMeta()) {
                return;
            }
            String chId = clickedItem.getItemMeta().getPersistentDataContainer().get(channelKey(), PersistentDataType.STRING);
            Settings.ChannelDef def = chId != null ? plugin.channels().get(chId) : null;
            if (def == null) {
                channels(player, page.page);
                return;
            }
            if (event.isShiftClick() && event.isLeftClick()
                    && plugin.channels().canDeleteBy(player, def.id())) {
                try {
                    plugin.channels().deleteCustom(player, def.id());
                    player.sendMessage(Texts.style(lang.get("msg.channel-deleted", "已删除频道 {0}", def.id())));
                } catch (Exception ex) {
                    player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                }
                channels(player, page.page);
                return;
            }
            if (plugin.channels().needsPasswordToJoin(player, def)) {
                player.closeInventory();
                PENDING.put(player.getUniqueId(), new Pending(Pending.Kind.CHANNEL_PASSWORD, def.id()));
                player.sendMessage(Texts.style("<gold>请输入频道 <yellow>" + def.id() + " <gold>的访问密码，或发送「取消」"));
                return;
            }
            if (event.isShiftClick() && event.isRightClick()) {
                boolean on = !plugin.channels().speaking(player).contains(def.id());
                try {
                    plugin.channels().setSpeak(player, def.id(), on);
                    player.sendMessage(Texts.style(lang.get("msg.speak-set", "发言 {0}: {1}", def.id(), on ? "开" : "关")));
                } catch (Exception ex) {
                    player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                }
            } else if (event.isRightClick()) {
                boolean on = !plugin.channels().listening(player).contains(def.id());
                try {
                    plugin.channels().setListen(player, def.id(), on);
                    player.sendMessage(Texts.style(lang.get("msg.listen-set", "收听 {0}: {1}", def.id(), on ? "开" : "关")));
                } catch (Exception ex) {
                    player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                }
            } else {
                try {
                    plugin.channels().setActive(player, def.id());
                    player.sendMessage(Texts.style(lang.get("msg.channel-set", "主频道: {0}", def.id())));
                } catch (Exception ex) {
                    player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                }
            }
            channels(player, page.page);
            return;
        }

        if (holder instanceof TitlePage page) {
            if (slot == 45) {
                home(player);
                return;
            }
            if (slot == 47) {
                plugin.titles().clear(player);
                player.sendMessage(Texts.style(lang.raw("msg.title-cleared", "已清除头衔")));
                titles(player, page.page);
                return;
            }
            if (slot == 49 && (Perms.has(player, "goodchat.admin") || Perms.has(player, "goodchat.title.create"))) {
                player.closeInventory();
                PENDING.put(player.getUniqueId(), Pending.createTitle());
                player.sendMessage(Texts.style(lang.raw("ui.create-title-hint",
                        "<gray>聊天输入: <white>id 显示MiniMessage</white>")));
                return;
            }
            if (slot == 48) {
                titles(player, page.page - 1);
                return;
            }
            if (slot == 50) {
                titles(player, page.page + 1);
                return;
            }
            if (slot == 51 && (Perms.has(player, "goodchat.title.rule")
                    || Perms.has(player, "goodchat.title.create"))) {
                player.closeInventory();
                PENDING.put(player.getUniqueId(), Pending.titleRule());
                player.sendMessage(Texts.style("<aqua>获取条件：聊天输入 <white>类型 头衔 [阈值] [权限]"));
                player.sendMessage(Texts.style("<gray>类型: chat_count / playtime / permission / group / first_join / join · 例: chat_count vip 100"));
                return;
            }
            if (slot == 52 && Perms.has(player, "goodchat.title.grant")) {
                player.closeInventory();
                PENDING.put(player.getUniqueId(), new Pending(Pending.Kind.TITLE_GRANT, ""));
                player.sendMessage(Texts.style("<yellow>聊天输入: 玩家原名 头衔ID；输入 取消 返回"));
                return;
            }
            if (slot < 0 || slot >= 45) {
                return;
            }
            ItemStack stack = event.getCurrentItem();
            if (stack == null || !stack.hasItemMeta()) {
                return;
            }
            String id = stack.getItemMeta().getPersistentDataContainer().get(titleKey(), PersistentDataType.STRING);
            if (id == null || id.isBlank()) {
                if (stack.getItemMeta().displayName() != null) {
                    id = PLAIN.serialize(stack.getItemMeta().displayName()).trim();
                }
            }
            if (id == null || id.isBlank()) {
                return;
            }
            try {
                List<String> eqs = plugin.titles().equipped(player);
                boolean on = eqs.contains(id.toLowerCase(Locale.ROOT));
                if (event.isRightClick()) {
                    plugin.titles().unequip(player, id);
                    player.sendMessage(Texts.style("<gray>已卸下头衔 " + id));
                } else if (event.isShiftClick()) {
                    if (Perms.has(player, "goodchat.admin")) {
                        plugin.storage().grantTitle(player.getUniqueId(), id);
                    }
                    plugin.titles().equipOnly(player, id);
                    player.sendMessage(Texts.style(lang.get("msg.title-equip", "已装备头衔: {0}", id)));
                } else if (on) {
                    plugin.titles().unequip(player, id);
                    player.sendMessage(Texts.style("<gray>已卸下头衔 " + id));
                } else {
                    if (Perms.has(player, "goodchat.admin")) {
                        plugin.storage().grantTitle(player.getUniqueId(), id);
                    }
                    plugin.titles().equip(player, id);
                    player.sendMessage(Texts.style(lang.get("msg.title-equip", "已装备头衔: {0}", id)));
                }
                var resolved = plugin.titles().resolve(player);
                if (!resolved.display().isBlank()) {
                    player.sendMessage(Texts.style("<gray>预览: ").append(Texts.style(resolved.display()))
                            .append(Texts.style("<white>" + player.getName())));
                }
            } catch (Exception ex) {
                player.sendMessage(Texts.style("<red>" + ex.getMessage()));
            }
            titles(player, page.page);
            return;
        }

        if (holder instanceof ShoutPage) {
            if (slot == 22) {
                home(player);
                return;
            }
            List<Settings.MegaphoneDef> megas = new ArrayList<>(plugin.settings().megaphones().values());
            if (slot < 0 || slot >= megas.size()) {
                return;
            }
            Settings.MegaphoneDef def = megas.get(slot);
            if (!Perms.has(player, def.permission())) {
                player.sendMessage(Texts.style(lang.raw("msg.no-permission", "没有权限")));
                return;
            }
            player.closeInventory();
            PENDING.put(player.getUniqueId(), Pending.shout(def.id()));
            player.sendMessage(Texts.style(lang.get("ui.shout-type-prompt",
                    "<yellow>输入大喇叭内容（类型 {0}），取消=取消", def.id())));
            return;
        }

        if (holder instanceof MutePage) {
            if (slot == 45) {
                home(player);
                return;
            }
            if (slot == 49) {
                player.closeInventory();
                PENDING.put(player.getUniqueId(), Pending.muteAdd());
                player.sendMessage(Texts.style(lang.raw("ui.mute-add-hint", "<gray>聊天输入玩家名")));
                return;
            }
            if (slot < 0 || slot >= 45) {
                return;
            }
            ItemStack stack = event.getCurrentItem();
            if (stack == null || stack.getItemMeta() == null) {
                return;
            }
            String raw = stack.getItemMeta().getPersistentDataContainer().get(muteKey(), PersistentDataType.STRING);
            if (raw == null || raw.isBlank()) {
                return;
            }
            try {
                UUID id = UUID.fromString(raw);
                String name = Bukkit.getOfflinePlayer(id).getName();
                plugin.mutes().unmute(player, id);
                player.sendMessage(Texts.style(lang.get("msg.unmuted", "已取消屏蔽 {0}",
                        name == null ? id.toString() : name)));
            } catch (Exception ignored) {
            }
            mutes(player);
        }
    }

    private interface GcHolder extends InventoryHolder {}

    private static void friends(Player player) {
        var storage = GoodChatPlugin.get().storage();
        Inventory inv = Bukkit.createInventory(new FriendPage(), 27, Texts.style("<aqua>好友"));
        String[] labels = {"申请", "接受", "拒绝", "删除"};
        int[] slots = {10, 12, 14, 16};
        for (int i = 0; i < slots.length; i++) inv.setItem(slots[i], item(Material.PLAYER_HEAD,
                "<aqua>" + labels[i], List.of(Texts.style("<gray>点击后输入玩家名"))));
        inv.setItem(22, item(Material.ARROW, "<gray>返回", List.of()));
        player.openInventory(inv);
        player.sendMessage(Texts.style("<aqua>好友：<white>" + friendNames(storage.friends(player.getUniqueId()))));
        player.sendMessage(Texts.style("<yellow>待处理申请：<white>" + friendNames(storage.friendRequests(player.getUniqueId()))));
    }

    private static String friendNames(java.util.Set<UUID> ids) {
        if (ids.isEmpty()) return "无";
        return ids.stream().map(Bukkit::getOfflinePlayer)
                .map(p -> p.getName() == null ? p.getUniqueId().toString() : p.getName())
                .sorted().collect(java.util.stream.Collectors.joining(", "));
    }

    private record FriendPage() implements GcHolder {
        @Override public Inventory getInventory() { return null; }
    }

    private static void mail(Player player) {
        var rows = GoodChatPlugin.get().storage().mail(player.getUniqueId(), 18);
        var ids = rows.stream().map(Storage.MailRow::id).toList();
        Inventory inv = Bukkit.createInventory(new MailPage(ids), 27, Texts.style("<aqua>消息盒子"));
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            String preview = row.message().length() > 45 ? row.message().substring(0, 45) + "..." : row.message();
            inv.setItem(i, item(row.read() ? Material.PAPER : Material.WRITABLE_BOOK,
                    "<aqua>#" + row.id() + " " + row.sender(), List.of(Texts.style("<gray>" + preview))));
        }
        if (player.isOp()) inv.setItem(22, item(Material.EMERALD, "<green>发送消息", List.of()));
        inv.setItem(26, item(Material.ARROW, "<gray>返回", List.of()));
        player.openInventory(inv);
    }

    private record MailPage(List<Long> ids) implements GcHolder {
        @Override public Inventory getInventory() { return null; }
    }

    private static void confirmSelfReport(Player player, String reason) {
        Inventory inv = Bukkit.createInventory(new SelfReportPage(reason), 27, Texts.style("<red>确认举报自己"));
        inv.setItem(11, item(Material.REDSTONE, "<red>确认提交举报",
                List.of(Texts.style("<gray>目标：" + player.getName()),
                        Texts.style("<gray>理由：" + (reason.isBlank() ? "未填写理由" : reason)))));
        inv.setItem(15, item(Material.BARRIER, "<gray>取消并返回", List.of()));
        player.openInventory(inv);
    }

    private record SelfReportPage(String reason) implements GcHolder {
        @Override public Inventory getInventory() { return null; }
    }

    public static final class HomeHolder implements GcHolder {
        @Override
        public Inventory getInventory() {
            return null;
        }
    }

    public static final class ChannelPage implements GcHolder {
        final int page;

        ChannelPage(int page) {
            this.page = Math.max(0, page);
        }

        @Override
        public Inventory getInventory() {
            return null;
        }
    }

    public static final class TitlePage implements GcHolder {
        final int page;

        TitlePage(int page) {
            this.page = Math.max(0, page);
        }

        @Override
        public Inventory getInventory() {
            return null;
        }
    }

    public static final class ShoutPage implements GcHolder {
        @Override
        public Inventory getInventory() {
            return null;
        }
    }

    public static final class MutePage implements GcHolder {
        @Override
        public Inventory getInventory() {
            return null;
        }
    }

    private record Pending(Kind kind, String id) {
        enum Kind { CREATE_CHANNEL, CHANNEL_PASSWORD, CREATE_TITLE, MUTE_ADD, SHOUT, FILTER, NICK, MENTION, TITLE_RULE, REPORT, FRIEND, MAIL, PROFILE_BIO, TITLE_GRANT }

        static Pending createChannel() {
            return new Pending(Kind.CREATE_CHANNEL, "");
        }

        static Pending createTitle() {
            return new Pending(Kind.CREATE_TITLE, "");
        }

        static Pending muteAdd() {
            return new Pending(Kind.MUTE_ADD, "");
        }

        static Pending shout(String id) {
            return new Pending(Kind.SHOUT, id);
        }

        static Pending filter() {
            return new Pending(Kind.FILTER, "");
        }

        static Pending nick() {
            return new Pending(Kind.NICK, "");
        }

        static Pending mention() {
            return new Pending(Kind.MENTION, "");
        }

        static Pending titleRule() {
            return new Pending(Kind.TITLE_RULE, "");
        }
    }
}
