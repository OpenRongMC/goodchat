package dev.rong.goodchat.ui;

import dev.rong.goodchat.GoodChatPlugin;
import dev.rong.goodchat.Lang;
import dev.rong.goodchat.Perms;
import dev.rong.goodchat.PlayerMode;
import dev.rong.goodchat.ScreenDisplay;
import dev.rong.goodchat.Settings;
import dev.rong.goodchat.Texts;
import dev.rong.goodchat.UiMode;
import dev.rong.goodchat.storage.Storage;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Dialog UI：
 * - 正文/固定按钮：完整中文 + MiniMessage 彩色
 * - 动态条目选择按钮：只用 #1/#2（避免中文 id / [头衔] 进按钮触发 Not a list）
 * - 频道：先点进详情，再选听/发/主频
 */
public final class DialogMenus {
    private DialogMenus() {
    }

    public static void profileDialog(Player player) {
        GoodChatPlugin plugin = GoodChatPlugin.get();
        List<Component> body = List.of(
                mm("<gray>原名 <white>" + player.getName()),
                mm("<gray>昵称 <white>" + plugin.nicknames().display(player)),
                mm("<gray>用户组 ").append(mm(plugin.settings().group(player).display())),
                mm("<gray>介绍 ").append(Component.text(plugin.profiles().bio(player.getUniqueId())).color(net.kyori.adventure.text.format.NamedTextColor.WHITE)));
        show(player, mm("<aqua>个人资料"), body, List.of(
                btn("<green>修改介绍", "<gray>最多 120 字", () -> profileBioForm(player)),
                btn("<white>修改昵称", "", () -> nickDialog(player)),
                btn("<gray>返回", "", () -> home(player))));
    }

    private static void profileBioForm(Player player) {
        GoodChatPlugin plugin = GoodChatPlugin.get();
        ActionButton save = ActionButton.create(mm("<green>保存"), null, 120,
                DialogAction.customClick((view, audience) -> {
                    try { plugin.profiles().setBio(player, text(view, "bio")); }
                    catch (Exception ex) { player.sendMessage(Texts.style("<red>" + ex.getMessage())); }
                    profileDialog(player);
                }, ClickCallback.Options.builder().uses(1).build()));
        form(player, mm("<aqua>编辑个人介绍"), List.of(mm("<gray>留空即清除")),
                List.of(DialogInput.text("bio", mm("<white>介绍"))
                        .initial(plugin.profiles().bio(player.getUniqueId())).maxLength(120).width(300).build()),
                List.of(save, btn("<gray>取消", "", () -> profileDialog(player))));
    }

    public static void groupDialog(Player player) {
        GoodChatPlugin plugin = GoodChatPlugin.get();
        if (!Perms.has(player, "goodchat.admin")) { home(player); return; }
        List<Component> body = new ArrayList<>();
        var groups = plugin.getConfig().getConfigurationSection("chat-groups");
        if (groups != null) for (String id : groups.getKeys(false)) {
            body.add(mm("<yellow>" + id + " <gray>→ ")
                    .append(mm(groups.getString(id + ".display", id)))
                    .append(mm(" <gray>· 指定玩家 " + groups.getStringList(id + ".players").size())));
        }
        show(player, mm("<red>用户组管理"), body, List.of(
                btn("<green>创建/修改组", "<gray>显示名与权限节点", () -> groupEditForm(player)),
                btn("<aqua>指定玩家所属组", "", () -> groupAssignForm(player)),
                btn("<red>移除指定玩家", "<gray>恢复权限自动匹配", () -> groupClearForm(player)),
                btn("<gray>返回", "", () -> home(player))));
    }

    private static void groupEditForm(Player player) {
        ActionButton save = ActionButton.create(mm("<green>保存"), null, 120,
                DialogAction.customClick((view, audience) -> {
                    String id = text(view, "id").trim().toLowerCase(Locale.ROOT);
                    String display = text(view, "display").trim();
                    String permission = text(view, "permission").trim();
                    if (!id.matches("[a-z0-9_-]{1,32}") || display.isBlank()) {
                        player.sendMessage(Texts.style("<red>组 ID 或显示名无效")); groupEditForm(player); return;
                    }
                    var config = GoodChatPlugin.get().getConfig();
                    config.set("chat-groups." + id + ".display", display);
                    config.set("chat-groups." + id + ".permission", permission);
                    GoodChatPlugin.get().saveConfig();
                    GoodChatPlugin.get().reloadAll();
                    groupDialog(player);
                }, ClickCallback.Options.builder().uses(1).build()));
        form(player, mm("<red>创建/修改组"), List.of(mm("<gray>已有组用相同 ID 修改")),
                List.of(DialogInput.text("id", mm("<white>组 ID")).initial("player").maxLength(32).width(200).build(),
                        DialogInput.text("display", mm("<white>显示名")).initial("<gray>普通玩家").maxLength(100).width(240).build(),
                        DialogInput.text("permission", mm("<white>权限节点，可空")).initial("").maxLength(120).width(240).build()),
                List.of(save, btn("<gray>取消", "", () -> groupDialog(player))));
    }

    private static void groupAssignForm(Player player) {
        groupPlayerForm(player, true);
    }

    private static void groupClearForm(Player player) {
        groupPlayerForm(player, false);
    }

    private static void groupPlayerForm(Player player, boolean assign) {
        ActionButton save = ActionButton.create(mm(assign ? "<green>指定" : "<red>移除"), null, 120,
                DialogAction.customClick((view, audience) -> {
                    String name = text(view, "name").trim();
                    String group = assign ? text(view, "group").trim().toLowerCase(Locale.ROOT) : "";
                    if (!name.matches("[A-Za-z0-9_]{3,16}") || assign && !group.matches("[a-z0-9_-]{1,32}")) {
                        player.sendMessage(Texts.style("<red>玩家名或组 ID 无效")); groupPlayerForm(player, assign); return;
                    }
                    Bukkit.dispatchCommand(player, "gchat group " + (assign ? "assign " + name + " " + group : "clear " + name));
                    groupDialog(player);
                }, ClickCallback.Options.builder().uses(1).build()));
        List<DialogInput> inputs = new ArrayList<>();
        inputs.add(DialogInput.text("name", mm("<white>玩家原名")).initial("").maxLength(16).width(220).build());
        if (assign) inputs.add(DialogInput.text("group", mm("<white>组 ID")).initial("player").maxLength(32).width(220).build());
        form(player, mm(assign ? "<red>指定组" : "<red>移除指定"), List.of(), inputs,
                List.of(save, btn("<gray>取消", "", () -> groupDialog(player))));
    }

    private static void grantTitleDialog(Player player) {
        if (!Perms.has(player, "goodchat.title.grant")) { titles(player, ""); return; }
        ActionButton save = ActionButton.create(mm("<green>发放并佩戴"), null, 120,
                DialogAction.customClick((view, audience) -> {
                    String name = text(view, "name").trim();
                    String id = text(view, "id").trim().toLowerCase(Locale.ROOT);
                    if (!name.matches("[A-Za-z0-9_]{3,16}") || !id.matches("[a-z0-9_-]{1,64}")) {
                        player.sendMessage(Texts.style("<red>玩家名或头衔 ID 无效")); grantTitleDialog(player); return;
                    }
                    Bukkit.dispatchCommand(player, "gchat title overhead " + name + " " + id);
                    titles(player, "");
                }, ClickCallback.Options.builder().uses(1).build()));
        form(player, mm("<gold>给他人戴头衔"), List.of(mm("<gray>支持在线及已缓存玩家")),
                List.of(DialogInput.text("name", mm("<white>玩家原名")).initial("").maxLength(16).width(200).build(),
                        DialogInput.text("id", mm("<white>头衔 ID")).initial("").maxLength(64).width(200).build()),
                List.of(save, btn("<gray>取消", "", () -> titles(player, ""))));
    }

    public static void home(Player player) {
        try {
            home0(player);
        } catch (Throwable t) {
            GoodChatPlugin.get().getLogger().warning("Dialog home 失败: " + t.getMessage());
            ChestMenus.home(player);
        }
    }

    private static void home0(Player player) {
        Lang lang = Lang.get();
        GoodChatPlugin plugin = GoodChatPlugin.get();
        List<Component> body = new ArrayList<>();
        body.add(mm("<gray>主频道 <white>" + plugin.channels().active(player)));
        body.add(mm("<gray>发言频道 <white>" + String.join(",", plugin.channels().speaking(player))));
        body.add(mm("<gray>收听 <white>" + String.join(",", plugin.channels().listening(player))));
        List<String> eqs = plugin.titles().equipped(player);
        if (eqs.isEmpty()) {
            body.add(mm("<gray>头衔 <dark_gray>未装备"));
        } else {
            body.add(mm("<gray>已佩戴(前→后): <yellow>" + String.join(" > ", eqs)));
            var resolved = plugin.titles().resolve(player);
            body.add(mm("<gray>显示 ").append(mm(resolved.display())).append(mm("<white>" + player.getName())));
        }

        boolean admin = Perms.has(player, "goodchat.admin");
        body.add(mm(admin
                ? "<dark_gray>管理可用: 创建频道/头衔 · 欢迎/定时 · 过滤"
                : "<dark_gray>普通玩家: 频道听发 · 装备头衔 · 喇叭 · 屏蔽 · 昵称 · 历史 · 举报"));

        List<ActionButton> buttons = new ArrayList<>();
        if (plugin.settings().reportEnabled() && (Perms.has(player, "goodchat.menu.report") || admin)) {
            buttons.add(btn("<red>举报", "<gray>填写玩家与理由", () -> reportDialog(player)));
        }
        if (Perms.has(player, "goodchat.friend")) {
            buttons.add(btn("<aqua>好友", "<gray>申请、接受、删除好友", () -> friendDialog(player)));
        }
        if (Perms.has(player, "goodchat.mail")) {
            buttons.add(btn("<aqua>消息盒子", "<gray>查收消息（管理员可发送）", () -> mailDialog(player)));
        }
        if (Perms.has(player, "goodchat.menu.channels") || admin) {
            buttons.add(btn("<aqua>频道管理", "<gray>进入后可选听/发（创建需权限）", () -> channels(player, "")));
        }
        if (Perms.has(player, "goodchat.menu.titles") || admin) {
            buttons.add(btn("<gold>头衔", admin ? "<gray>装备 / 创建" : "<gray>装备已拥有的头衔", () -> titles(player, "")));
        }
        buttons.add(btn("<aqua>个人资料", "<gray>查看与编辑介绍", () -> profileDialog(player)));
        buttons.add(btn("<aqua>查看显示效果", "<gray>在聊天栏预览效果与头顶头衔", () -> {
            player.performCommand("gchat preview");
        }));
        if (admin) buttons.add(btn("<red>用户组管理", "<gray>指定玩家、修改显示与权限", () -> groupDialog(player)));
        if (Perms.has(player, "goodchat.menu.shout") || admin) {
            buttons.add(btn("<yellow>大喇叭", "<gray>选择类型发送", () -> shouts(player)));
        }
        if (plugin.settings().featureMute() && (Perms.has(player, "goodchat.menu.mute") || admin)) {
            buttons.add(btn("<red>屏蔽列表", "<gray>添加或取消屏蔽", () -> mutes(player)));
        }
        if (plugin.settings().nicknameEnabled() && (Perms.has(player, "goodchat.menu.nick") || Perms.has(player, plugin.settings().nicknamePerm()))) {
            buttons.add(btn("<white>改昵称", "<gray>Dialog 输入", () -> nickDialog(player)));
        }
        if (plugin.settings().historyEnabled() && (Perms.has(player, "goodchat.menu.history") || admin)) {
            buttons.add(btn("<gray>聊天记录", "<gray>当前主频道", () -> historyDialog(player)));
        }
        if (plugin.settings().mentionEnabled() && Perms.has(player, "goodchat.mention")) {
            buttons.add(btn("<yellow>@ 玩家", "<gray>界面里选人并发送消息", () -> mentionPick(player)));
        }
        if (plugin.settings().mentionEnabled()) {
            ScreenDisplay.Mode mm = plugin.displayPrefs() == null
                    ? ScreenDisplay.Mode.parse(plugin.settings().mentionDisplay())
                    : plugin.displayPrefs().mentionMode(player);
            buttons.add(btn("<yellow>@提醒方式", "<gray>当前: " + mm.label(), () -> mentionDisplayPick(player)));
        }
        if (Perms.has(player, "goodchat.menu.welcome") || Perms.has(player, "goodchat.welcome")) {
            if (plugin.runtime() != null && plugin.runtime().canEditWelcome()) {
                buttons.add(btn("<green>欢迎文本", "<gray>查看/追加/预览", () -> welcomeDialog(player)));
            }
        }
        if (Perms.has(player, "goodchat.menu.schedule") || Perms.has(player, "goodchat.schedule")) {
            if (plugin.runtime() != null && plugin.runtime().canEditScheduled()) {
                buttons.add(btn("<green>定时消息", "<gray>列表/添加/预览", () -> scheduleDialog(player)));
            }
        }
        if (Perms.has(player, "goodchat.menu.filter") || Perms.has(player, "goodchat.filter")) {
            buttons.add(btn("<light_purple>违禁词", "<gray>添加或移除", () -> filterDialog(player)));
        }
        if (Perms.has(player, "goodchat.bridge")) {
            String st = plugin.bridge() == null ? "off" : plugin.bridge().statusLine();
            buttons.add(btn("<dark_aqua>跨服桥", "<gray>当前: " + st, () -> {
                show(player, mm("<dark_aqua>跨服桥状态"),
                        List.of(
                                mm("<gray>当前状态 <white>" + st),
                                mm("<gray>服务器 ID <yellow>" + plugin.settings().serverId())),
                        List.of(btn("<gray>返回", "", () -> home(player))));
            }));
        }
        if (admin && plugin.qqBridge() != null) {
            buttons.add(btn("<aqua>QQ 群服互联", "<gray>查看 OneBot/官方桥状态", () -> qqStatusDialog(player)));
        }
        if (Perms.canComplex(player)) {
            buttons.add(btn(PlayerMode.complex(player) ? "<green>切换简易" : "<aqua>切换复杂",
                    "<gray>界面模式", () -> {
                        PlayerMode.toggle(player);
                        home(player);
                    }));
        }
        if (UiMode.canToggle(player)) {
            buttons.add(btn("<white>切到箱子界面", "<gray>不用 Dialog", () -> {
                UiMode.setChest(player, true);
                ChestMenus.home(player);
            }));
        }
        show(player, mm(lang.raw("ui.home-title", "<gold>GoodChat")), body, buttons);
    }

    public static void qqStatusDialog(Player player) {
        GoodChatPlugin plugin = GoodChatPlugin.get();
        if (!Perms.has(player, "goodchat.admin") || plugin.qqBridge() == null) {
            home(player);
            return;
        }
        List<Component> body = new ArrayList<>();
        for (String line : plugin.qqBridge().statusLines()) {
            body.add(mm(line));
        }
        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(btn("<aqua>刷新状态", "", () -> qqStatusDialog(player)));
        buttons.add(btn("<gray>返回", "", () -> home(player)));
        show(player, mm("<aqua>QQ 群服互联"), body, buttons);
    }

    public static void channels(Player player) {
        channels(player, "", 0);
    }

    public static void channels(Player player, String query) {
        channels(player, query, 0);
    }

    public static void channels(Player player, String query, int page) {
        try {
            channels0(player, query == null ? "" : query.trim(), Math.max(0, page));
        } catch (Throwable t) {
            GoodChatPlugin.get().getLogger().warning("Dialog channels 失败: " + t.getMessage());
            ChestMenus.channels(player, 0);
        }
    }

    private static void channels0(Player player, String query, int page) {
        Lang lang = Lang.get();
        GoodChatPlugin plugin = GoodChatPlugin.get();
        String q = query.toLowerCase(Locale.ROOT);
        List<Settings.ChannelDef> list = new ArrayList<>();
        for (Settings.ChannelDef def : plugin.channels().all().values()) {
            if (!q.isEmpty()) {
                String plain = Texts.plain(Texts.style(def.display())).toLowerCase(Locale.ROOT);
                if (!def.id().contains(q) && !plain.contains(q)) continue;
            }
            list.add(def);
        }
        String active = plugin.channels().active(player);
        var listening = plugin.channels().listening(player);
        var speaking = plugin.channels().speaking(player);

        final int pageSize = 10;
        int totalPages = Math.max(1, (list.size() + pageSize - 1) / pageSize);
        int curPage = Math.min(Math.max(0, page), totalPages - 1);
        int start = curPage * pageSize;
        int end = Math.min(list.size(), start + pageSize);

        List<Component> body = new ArrayList<>();
        body.add(mm("<gray>点 <white>#编号 <gray>进入频道详情 · 第 <white>" + (curPage + 1) + "/" + totalPages + " <gray>页（共 " + list.size() + " 个）"));
        body.add(mm("<gray>搜索: <white>" + (q.isEmpty() ? "全部" : q)
                + " <gray>· 主频 <yellow>" + empty(active, "无")));
        body.add(mm("<gray>发言 <white>" + empty(String.join(",", speaking), "无")));
        if (list.isEmpty()) {
            body.add(mm("<dark_gray>（没有匹配的频道）"));
        }
        for (int i = start; i < end; i++) {
            Settings.ChannelDef def = list.get(i);
            boolean isActive = def.id().equals(active);
            boolean hear = listening.contains(def.id());
            boolean speak = speaking.contains(def.id());
            boolean needPass = plugin.channels().needsPasswordToJoin(player, def);
            body.add(mm("<white>#" + (i + 1) + " <yellow>" + def.id() + " ")
                    .append(mm(def.display()))
                    .append(mm((isActive ? " <green>[主]" : "")
                            + (needPass ? " <gold>[需密码]" : "")
                            + (speak ? " <yellow>[发]" : " <dark_gray>[发关]")
                            + (hear ? " <aqua>[听]" : " <dark_gray>[听关]"))));
        }

        List<ActionButton> buttons = new ArrayList<>();
        for (int i = start; i < end; i++) {
            Settings.ChannelDef def = list.get(i);
            int num = i + 1;
            String channelId = def.id();
            buttons.add(pickBtn(num, "打开 " + def.id(), () -> channelDetail(player, channelId, query, curPage)));
        }
        if (curPage > 0) {
            buttons.add(btn("<white>上一页", "<gray>第 " + curPage + " 页", () -> channels(player, query, curPage - 1)));
        }
        if (curPage + 1 < totalPages) {
            buttons.add(btn("<white>下一页", "<gray>第 " + (curPage + 2) + " 页", () -> channels(player, query, curPage + 1)));
        }
        buttons.add(btn("<aqua>搜索频道", "<gray>按 id 或显示名", () -> channelSearch(player, query)));
        if (!q.isEmpty()) {
            buttons.add(btn("<gray>清除搜索", "", () -> channels(player, "", 0)));
        }
        buttons.add(btn("<white>箱子完整列表", "", () -> ChestMenus.channels(player, curPage)));
        if (Perms.has(player, "goodchat.channel.create") || Perms.has(player, "goodchat.admin")) {
            buttons.add(btn("<green>创建频道", "", () -> createChannel(player)));
        }
        buttons.add(btn("<gray>返回", "", () -> home(player)));
        show(player, mm(lang.raw("ui.channels-title", "<aqua>频道")), body, buttons);
    }

    public static void channelDetail(Player player, String channelId, String backQuery) {
        channelDetail(player, channelId, backQuery, 0);
    }

    /** 点进频道后再选：密码加入 / 主频 / 发言 / 收听 / 管理 */
    public static void channelDetail(Player player, String channelId, String backQuery, int backPage) {
        GoodChatPlugin plugin = GoodChatPlugin.get();
        Settings.ChannelDef def = plugin.channels().get(channelId);
        if (def == null) {
            channels(player, backQuery, backPage);
            return;
        }
        boolean hasAccess = plugin.channels().canAccess(player, def);
        boolean needPass = plugin.channels().needsPasswordToJoin(player, def);
        boolean hear = plugin.channels().listening(player).contains(def.id());
        boolean speak = plugin.channels().speaking(player).contains(def.id());
        boolean isActive = plugin.channels().active(player).equals(def.id());
        boolean forcedListen = plugin.settings().isForcedChannel(def.id());

        List<Component> body = new ArrayList<>();
        body.add(mm("<gray>频道 id <yellow>" + def.id()));
        body.add(mm("<gray>显示 ").append(mm(def.display())));
        body.add(mm("<gray>状态: "
                + (isActive ? "<green>主频道 " : "<dark_gray>非主频 ")
                + (speak ? "<yellow>发言中 " : "<dark_gray>未发言 ")
                + (forcedListen ? "<gold>强制收听" : (hear ? "<aqua>收听中" : "<dark_gray>未收听"))));
        if (def.isPrivate()) {
            body.add(mm(needPass ? "<gold>私密频道（需输入密码加入）" : "<gold>私密频道（已获得访问权）"));
        }
        body.add(mm(def.crossServer() ? "<aqua>跨服: 开" : "<dark_gray>跨服: 关"));

        List<ActionButton> buttons = new ArrayList<>();
        if (needPass) {
            buttons.add(btn("<gold>输入密码加入", "<gray>验证密码后加入并设为主频道",
                    () -> channelPasswordJoin(player, def.id(), backQuery, backPage)));
        }
        if (hasAccess) {
            buttons.add(btn("<green>在此发一条",
                    "<gray>只发到本频道，不改发言开关",
                    () -> channelSendOne(player, def.id(), backQuery, backPage)));
            if (!isActive) {
                buttons.add(btn("<white>设为主频道", "<gray>同时开启发言与收听", () -> {
                    try {
                        plugin.channels().setActive(player, def.id());
                        player.sendMessage(Texts.style(Lang.get().get("msg.channel-set", "主频道: {0}", def.id())));
                    } catch (Exception ex) {
                        player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                    }
                    channelDetail(player, def.id(), backQuery, backPage);
                }));
            }
            buttons.add(btn(speak ? "<yellow>关闭持续发言" : "<green>开启发言(持续)",
                    speak ? "<gray>关掉后普通聊天不再发到此频道" : "<gray>多开：聊天会同时发到此频道", () -> {
                        try {
                            plugin.channels().setSpeak(player, def.id(), !speak);
                            player.sendMessage(Texts.style(Lang.get().get("msg.speak-set", "发言 {0}: {1}",
                                    def.id(), !speak ? "开" : "关")));
                        } catch (Exception ex) {
                            player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                        }
                        channelDetail(player, def.id(), backQuery, backPage);
                    }));
            if (!forcedListen) {
                buttons.add(btn(hear ? "<aqua>取消收听" : "<green>开始收听",
                        "<gray>是否接收此频道消息", () -> {
                            try {
                                plugin.channels().setListen(player, def.id(), !hear);
                                player.sendMessage(Texts.style(Lang.get().get("msg.listen-set", "收听 {0}: {1}",
                                        def.id(), !hear ? "开" : "关")));
                            } catch (Exception ex) {
                                player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                            }
                            channelDetail(player, def.id(), backQuery, backPage);
                        }));
            }
        }
        if (plugin.channels().canManage(player, def.id())) {
            buttons.add(btn("<gold>管理频道", "<gray>管理员与设置", () -> manageChannel(player, def.id())));
            if (Perms.has(player, "goodchat.channel.cross")
                    && !plugin.settings().channels().containsKey(def.id().toLowerCase(Locale.ROOT))) {
                buttons.add(btn(def.crossServer() ? "<yellow>关闭跨服" : "<aqua>开启跨服",
                        "<gray>需各服同 id 频道", () -> {
                            try {
                                plugin.channels().setCrossServer(player, def.id(), !def.crossServer());
                                player.sendMessage(Texts.style(def.crossServer() ? "<gray>已关闭跨服" : "<aqua>已开启跨服"));
                            } catch (Exception ex) {
                                player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                            }
                            channelDetail(player, def.id(), backQuery, backPage);
                        }));
            }
        }
        if (plugin.channels().canDeleteBy(player, def.id())) {
            buttons.add(btn("<dark_red>删除频道", "<gray>需要二次确认",
                    () -> confirmDeleteChannel(player, def.id(), backQuery, backPage)));
        }
        buttons.add(btn("<gray>返回列表", "", () -> channels(player, backQuery, backPage)));
        show(player, mm("<aqua>频道 · " + def.id()), body, buttons);
    }

    private static void channelPasswordJoin(Player player, String channelId, String backQuery, int backPage) {
        ActionButton submit = ActionButton.create(mm("<gold>加入"), null, 120,
                DialogAction.customClick((view, audience) -> {
                    if (!player.isOnline()) return;
                    String pass = text(view, "pass");
                    try {
                        GoodChatPlugin.get().channels().joinWithPassword(player, channelId, pass);
                        player.sendMessage(Texts.style(Lang.get().get("msg.channel-set", "主频道: {0}", channelId)));
                    } catch (Exception ex) {
                        player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                    }
                    channelDetail(player, channelId, backQuery, backPage);
                }, ClickCallback.Options.builder().uses(1).build()));
        form(player, mm("<gold>加入私密频道 · " + channelId),
                List.of(mm("<gray>请输入该频道的访问密码")),
                List.of(DialogInput.text("pass", mm("<white>密码")).initial("").maxLength(64).width(220).build()),
                List.of(submit, btn("<gray>取消", "", () -> channelDetail(player, channelId, backQuery, backPage))));
    }

    private static void confirmDeleteChannel(Player player, String channelId, String backQuery, int backPage) {
        show(player, mm("<dark_red>确认删除频道"),
                List.of(
                        mm("<gray>即将删除/禁用频道 <yellow>" + channelId),
                        mm("<red>此操作不可撤销（自定义频道将清理成员与权限记录）")),
                List.of(
                        btn("<dark_red>确认删除", "", () -> {
                            try {
                                GoodChatPlugin.get().channels().deleteCustom(player, channelId);
                                player.sendMessage(Texts.style("<gray>已删除/禁用频道 " + channelId));
                            } catch (Exception ex) {
                                player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                            }
                            channels(player, backQuery, backPage);
                        }),
                        btn("<gray>取消", "", () -> channelDetail(player, channelId, backQuery, backPage))));
    }

    public static void channelSendOne(Player player, String channelId, String backQuery) {
        channelSendOne(player, channelId, backQuery, 0);
    }

    /** 只往指定频道发一条，不改 speak / 不关 global。 */
    public static void channelSendOne(Player player, String channelId, String backQuery, int backPage) {
        ActionButton send = ActionButton.create(mm("<green>发送"), null, 120,
                DialogAction.customClick((view, audience) -> {
                    if (!player.isOnline()) return;
                    String msg = text(view, "msg");
                    if (msg.isBlank()) {
                        channelDetail(player, channelId, backQuery, backPage);
                        return;
                    }
                    if (GoodChatPlugin.get().pipeline().handle(player, msg, channelId)) {
                        player.sendMessage(Texts.style("<gray>已发到 <yellow>" + channelId
                                + " <dark_gray>（未改发言开关）"));
                    }
                    channelDetail(player, channelId, backQuery, backPage);
                }, ClickCallback.Options.builder().uses(1).build()));
        form(player, mm("<green>发到 · " + channelId),
                List.of(
                        mm("<gray>只发这一条到本频道"),
                        mm("<gray>不会关掉 global 或其他持续发言")
                ),
                List.of(DialogInput.text("msg", mm("<white>内容")).initial("").maxLength(256).width(300).build()),
                List.of(send, ActionButton.create(mm("<gray>取消"), null, 100,
                        DialogAction.customClick((v, a) -> channelDetail(player, channelId, backQuery, backPage),
                                ClickCallback.Options.builder().uses(1).build()))));
    }

    private static void channelSearch(Player player, String current) {
        ActionButton submit = ActionButton.create(mm("<aqua>搜索"), null, 120,
                DialogAction.customClick((view, audience) -> {
                    if (!player.isOnline()) return;
                    channels(player, text(view, "q"));
                }, ClickCallback.Options.builder().uses(1).build()));
        form(player, mm("<aqua>搜索频道"),
                List.of(mm("<gray>输入 id 或显示名关键字，留空=全部")),
                List.of(DialogInput.text("q", mm("<white>关键字"))
                        .initial(current == null ? "" : current).maxLength(32).width(200).build()),
                List.of(submit, ActionButton.create(mm("<gray>取消"), null, 100,
                        DialogAction.customClick((v, a) -> channels(player, current),
                                ClickCallback.Options.builder().uses(1).build()))));
    }

    public static void manageChannel(Player player, String channelId) {
        GoodChatPlugin plugin = GoodChatPlugin.get();
        if (!plugin.channels().canManage(player, channelId)) {
            player.sendMessage(Texts.style("<red>不是该频道的创建者/管理员"));
            channels(player, "");
            return;
        }
        List<Component> body = new ArrayList<>();
        body.add(mm("<gray>频道 <yellow>" + channelId));
        body.add(mm("<gray>创建者 <white>" + empty(plugin.channels().ownerName(channelId), "-")));
        body.add(mm("<gray>管理员 <white>" + String.join(", ", plugin.channels().adminNames(channelId))));
        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(btn("<yellow>添加管理员", "<gray>输入在线玩家名", () -> staffInput(player, channelId, true)));
        buttons.add(btn("<red>移除管理员", "", () -> staffInput(player, channelId, false)));
        if (plugin.channels().canDeleteBy(player, channelId)) {
            buttons.add(btn("<dark_red>删除频道", "<red>需要二次确认",
                    () -> confirmDeleteChannel(player, channelId, "", 0)));
        }
        buttons.add(btn("<gray>返回", "", () -> channelDetail(player, channelId, "")));
        show(player, mm("<gold>管理 · " + channelId), body, buttons);
    }

    private static void staffInput(Player player, String channelId, boolean add) {
        ActionButton submit = ActionButton.create(mm(add ? "<green>添加" : "<red>移除"), null, 120,
                DialogAction.customClick((view, audience) -> {
                    if (!player.isOnline()) return;
                    String name = text(view, "name");
                    Player target = Bukkit.getPlayerExact(name);
                    if (target == null) {
                        player.sendMessage(Texts.style("<red>玩家不在线"));
                        manageChannel(player, channelId);
                        return;
                    }
                    try {
                        if (add) GoodChatPlugin.get().channels().addAdmin(player, channelId, target.getUniqueId());
                        else GoodChatPlugin.get().channels().removeAdmin(player, channelId, target.getUniqueId());
                        player.sendMessage(Texts.style("<green>已更新管理员: " + target.getName()));
                    } catch (Exception ex) {
                        player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                    }
                    manageChannel(player, channelId);
                }, ClickCallback.Options.builder().uses(1).build()));
        form(player, mm(add ? "<green>添加管理员" : "<red>移除管理员"),
                List.of(mm("<gray>频道 <yellow>" + channelId)),
                List.of(DialogInput.text("name", mm("<white>玩家名")).initial("").maxLength(16).width(200).build()),
                List.of(submit, ActionButton.create(mm("<gray>返回"), null, 100,
                        DialogAction.customClick((v, a) -> manageChannel(player, channelId),
                                ClickCallback.Options.builder().uses(1).build()))));
    }

    public static void createChannel(Player player) {
        Lang lang = Lang.get();
        String suggest = GoodChatPlugin.get().channels().nextAutoId();
        boolean canCross = Perms.has(player, "goodchat.channel.cross");
        List<SingleOptionDialogInput.OptionEntry> privOpts = List.of(
                SingleOptionDialogInput.OptionEntry.create("no", mm("<white>公开"), true),
                SingleOptionDialogInput.OptionEntry.create("yes", mm("<gold>私密"), false)
        );
        List<SingleOptionDialogInput.OptionEntry> crossOpts = List.of(
                SingleOptionDialogInput.OptionEntry.create("no", mm("<white>仅本服"), true),
                SingleOptionDialogInput.OptionEntry.create("yes", mm("<aqua>跨服同步"), false)
        );
        ActionButton submit = ActionButton.create(mm("<green>创建"), null, 120,
                DialogAction.customClick((view, audience) -> {
                    if (!player.isOnline()) return;
                    String id = text(view, "cid");
                    String display = text(view, "disp");
                    String pass = text(view, "pass");
                    boolean priv = "yes".equalsIgnoreCase(text(view, "priv"));
                    boolean cross = canCross && "yes".equalsIgnoreCase(text(view, "cross"));
                    try {
                        String used = GoodChatPlugin.get().channels().create(player, id, display, cross, priv, pass);
                        player.sendMessage(Texts.style(lang.get("msg.channel-created", "已创建频道 {0}", used)));
                        if (display != null && !display.isBlank()) {
                            player.sendMessage(Texts.style("<gray>显示名: ").append(Texts.style(display)));
                        }
                        if (cross) {
                            player.sendMessage(Texts.style("<aqua>已开启跨服（各服需同 id 且 bridge 已开）"));
                        }
                        channelDetail(player, used, "", 0);
                        return;
                    } catch (Exception ex) {
                        player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                    }
                    channels(player, "", 0);
                }, ClickCallback.Options.builder().uses(1).build()));
        List<DialogInput> inputs = new ArrayList<>();
        inputs.add(DialogInput.text("cid", mm("<white>频道 id（可空=自动）")).initial("").maxLength(32).width(200).build());
        inputs.add(DialogInput.text("disp", mm("<white>显示名（中文/彩色）")).initial("<green>新频道").maxLength(64).width(260).build());
        inputs.add(DialogInput.text("pass", mm("<white>密码（可空）")).initial("").maxLength(64).width(200).build());
        inputs.add(DialogInput.singleOption("priv", mm("<white>是否私密"), privOpts).width(200).build());
        if (canCross) {
            inputs.add(DialogInput.singleOption("cross", mm("<white>跨服"), crossOpts).width(200).build());
        }
        form(player, mm("<green>创建频道"),
                List.of(
                        mm("<gray>创建后你是频道主"),
                        mm("<gray>id 可留空自动用 <yellow>" + suggest + " <gray>（c1/c2…）"),
                        mm("<gray>显示名可用中文和彩色，例如 <green>交易频道"),
                        mm(canCross ? "<gray>跨服需 Redis/TCP bridge 与各服同频道 id" : "<dark_gray>无跨服权限则仅本服")
                ),
                inputs,
                List.of(submit, ActionButton.create(mm("<gray>取消"), null, 100,
                        DialogAction.customClick((v, a) -> channels(player, ""), ClickCallback.Options.builder().uses(1).build()))));
    }

    public static void titles(Player player) {
        titles(player, "");
    }

    public static void titles(Player player, String query) {
        try {
            titles0(player, query == null ? "" : query.trim());
        } catch (Throwable t) {
            GoodChatPlugin.get().getLogger().warning("Dialog titles 失败: " + t.getMessage());
            ChestMenus.titles(player, 0);
        }
    }

    private static void titles0(Player player, String query) {
        Lang lang = Lang.get();
        GoodChatPlugin plugin = GoodChatPlugin.get();
        String q = query.toLowerCase(Locale.ROOT);
        Map<String, Settings.TitleDef> avail = plugin.titles().available(player);
        List<Map.Entry<String, Settings.TitleDef>> list = new ArrayList<>();
        for (Map.Entry<String, Settings.TitleDef> e : avail.entrySet()) {
            if (!q.isEmpty()) {
                String plain = Texts.plain(Texts.style(e.getValue().display())).toLowerCase(Locale.ROOT);
                if (!e.getKey().contains(q) && !plain.contains(q)) continue;
            }
            list.add(e);
        }
        List<String> equipped = plugin.titles().equipped(player);
        int max = plugin.settings().maxEquippedTitles();

        List<Component> body = new ArrayList<>();
        body.add(mm("<gray>点 <white>#编号 <gray>进入头衔（可多戴、调顺序、编辑）"));
        body.add(mm("<gray>已佩戴 " + equipped.size() + "/" + max + ": <yellow>"
                + (equipped.isEmpty() ? "无" : String.join(" > ", equipped))));
        var resolved = plugin.titles().resolve(player);
        if (!resolved.display().isBlank()) {
            body.add(mm("<gray>预览 ").append(mm(resolved.display())).append(mm("<white>" + player.getName())));
        }
        int limit = Math.min(list.size(), 12);
        for (int i = 0; i < limit; i++) {
            Map.Entry<String, Settings.TitleDef> e = list.get(i);
            int slot = equipped.indexOf(e.getKey());
            String mark = slot >= 0 ? "<green>#" + (slot + 1) : "<dark_gray>○";
            body.add(mm("<white>#" + (i + 1) + " " + mark + " <yellow>" + e.getKey() + " <gray>| ")
                    .append(mm(e.getValue().display())));
        }
        if (list.isEmpty()) body.add(mm("<dark_gray>（暂无头衔）"));

        List<ActionButton> buttons = new ArrayList<>();
        for (int i = 0; i < limit; i++) {
            String id = list.get(i).getKey();
            buttons.add(pickBtn(i + 1, id, () -> titleDetail(player, id, query)));
        }
        buttons.add(btn("<aqua>佩戴顺序", "<gray>调整前→后", () -> titleOrder(player, query)));
        buttons.add(btn("<red>清空佩戴", "", () -> {
            plugin.titles().clear(player);
            titles(player, query);
        }));
        buttons.add(btn("<aqua>搜索", "", () -> titleSearch(player, query)));
        if (Perms.has(player, "goodchat.admin") || Perms.has(player, "goodchat.title.create")) {
            buttons.add(btn("<green>创建头衔", "", () -> createTitle(player)));
        }
        if (Perms.has(player, "goodchat.title.rule") || Perms.has(player, "goodchat.title.create")) {
            buttons.add(btn("<aqua>获取条件", "<gray>增删条件", () -> titleRulesDialog(player)));
        }
        if (Perms.has(player, "goodchat.title.grant")) {
            buttons.add(btn("<green>给他人佩戴", "<gray>发放并立即显示在头顶", () -> grantTitleDialog(player)));
        }
        buttons.add(btn("<white>箱子列表", "", () -> ChestMenus.titles(player, 0)));
        buttons.add(btn("<gray>返回", "", () -> home(player)));
        show(player, mm(lang.raw("ui.titles-title", "<gold>头衔")), body, buttons);
    }

    /** 头衔获取条件管理：列出规则，可增删、可恢复配置。 */
    public static void titleRulesDialog(Player player) {
        GoodChatPlugin plugin = GoodChatPlugin.get();
        if (!Perms.has(player, "goodchat.title.rule") && !Perms.has(player, "goodchat.title.create")) {
            player.sendMessage(Texts.style(Lang.get().raw("msg.no-permission", "没有权限")));
            titles(player, "");
            return;
        }
        if (plugin.runtime() == null) {
            player.sendMessage(Texts.style("<red>运行时内容未加载"));
            home(player);
            return;
        }
        boolean editable = plugin.runtime().canEditTitleRules();
        List<Settings.TitleRule> rules = new ArrayList<>(plugin.runtime().effectiveTitleRules());
        List<Component> body = new ArrayList<>();
        body.add(mm("<gray>自动获得规则 <white>" + rules.size() + " <gray>条"
                + (editable ? "" : " <red>(config 已锁定 title-rules.fixed)")));
        int limit = Math.min(rules.size(), 10);
        for (int i = 0; i < limit; i++) {
            Settings.TitleRule rule = rules.get(i);
            body.add(mm("<white>#" + (i + 1) + " <yellow>" + rule.titleId()
                    + " <gray>← " + typeLabel(rule.type())
                    + conditionText(rule)));
        }
        if (rules.isEmpty()) body.add(mm("<dark_gray>（还没有获取条件）"));
        List<ActionButton> buttons = new ArrayList<>();
        if (editable) {
            for (int i = 0; i < limit; i++) {
                String id = rules.get(i).id();
                if (plugin.runtime().isFolderTitleRule(id)) continue;
                buttons.add(pickBtn(i + 1, "删除 " + id, () -> show(player, mm("<red>确认删除规则"),
                        List.of(mm("<gray>确认删除头衔获取规则 <yellow>" + id + " <gray>?")),
                        List.of(
                                btn("<red>确认删除", "", () -> {
                                    try {
                                        plugin.runtime().removeTitleRule(id);
                                        player.sendMessage(Texts.style("<gray>已删除条件 " + id));
                                    } catch (Exception ex) {
                                        player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                                    }
                                    titleRulesDialog(player);
                                }),
                                btn("<gray>取消", "", () -> titleRulesDialog(player))))));
            }
            buttons.add(btn("<green>添加条件", "<gray>选类型→选头衔→填阈值", () -> titleRuleTypePick(player)));
            buttons.add(btn("<yellow>恢复配置", "<gray>清空界面改动", () -> {
                try {
                    plugin.runtime().resetTitleRulesToConfig();
                    player.sendMessage(Texts.style("<gray>已恢复 config.yml 的获取条件"));
                } catch (Exception ex) {
                    player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                }
                titleRulesDialog(player);
            }));
        }
        buttons.add(btn("<gray>返回", "", () -> titles(player, "")));
        show(player, mm("<aqua>头衔 · 获取条件"), body, buttons);
    }

    private static void titleRuleTypePick(Player player) {
        List<String> types = List.of("chat_count", "playtime_minutes", "permission", "group", "first_join", "join",
                "player_kills", "mob_kills", "deaths", "experience_level", "world");
        List<Component> body = new ArrayList<>();
        body.add(mm("<gray>先选条件类型"));
        List<ActionButton> buttons = new ArrayList<>();
        for (int i = 0; i < types.size(); i++) {
            String type = types.get(i);
            body.add(mm("<white>#" + (i + 1) + " <aqua>" + typeLabel(type)));
            buttons.add(pickBtn(i + 1, type, () -> titleRuleTitlePick(player, type)));
        }
        buttons.add(btn("<gray>返回", "", () -> titleRulesDialog(player)));
        show(player, mm("<aqua>获取条件 · 类型"), body, buttons);
    }

    private static void titleRuleTitlePick(Player player, String type) {
        GoodChatPlugin plugin = GoodChatPlugin.get();
        List<String> ids = new ArrayList<>();
        ids.addAll(plugin.settings().builtinTitles().keySet());
        ids.addAll(plugin.storage().listTitles().keySet());
        java.util.LinkedHashSet<String> unique = new java.util.LinkedHashSet<>();
        for (String id : ids) {
            if (id != null && !id.isBlank()) unique.add(id.toLowerCase(Locale.ROOT));
        }
        List<String> list = new ArrayList<>(unique);
        List<Component> body = new ArrayList<>();
        body.add(mm("<gray>类型 <aqua>" + typeLabel(type) + " <gray>· 选一个头衔"));
        int limit = Math.min(list.size(), 12);
        for (int i = 0; i < limit; i++) {
            body.add(mm("<white>#" + (i + 1) + " <yellow>" + list.get(i)));
        }
        if (list.isEmpty()) body.add(mm("<dark_gray>（还没有头衔，先用「创建头衔」）"));
        List<ActionButton> buttons = new ArrayList<>();
        for (int i = 0; i < limit; i++) {
            String id = list.get(i);
            buttons.add(pickBtn(i + 1, id, () -> titleRuleForm(player, type, id)));
        }
        buttons.add(btn("<gray>返回", "", () -> titleRuleTypePick(player)));
        show(player, mm("<aqua>获取条件 · 头衔"), body, buttons);
    }

    private static void titleRuleForm(Player player, String type, String titleId) {
        GoodChatPlugin plugin = GoodChatPlugin.get();
        boolean needsNumber = List.of("chat_count", "playtime_minutes", "player_kills", "mob_kills", "deaths", "experience_level").contains(type);
        boolean groupRule = "group".equalsIgnoreCase(type);
        boolean worldRule = "world".equalsIgnoreCase(type);
        boolean needsPerm = "permission".equalsIgnoreCase(type) || groupRule || worldRule;
        List<DialogInput> inputs = new ArrayList<>();
        if (needsNumber) {
            String unit = switch (type.toLowerCase(Locale.ROOT)) {
                case "chat_count" -> "发言条数";
                case "playtime_minutes" -> "分钟";
                case "player_kills" -> "击杀玩家数";
                case "mob_kills" -> "击杀生物数";
                case "deaths" -> "死亡次数";
                case "experience_level" -> "经验等级";
                default -> "数值";
            };
            inputs.add(DialogInput.text("num", mm("<white>阈值（" + unit + "）"))
                    .initial("100").maxLength(9).width(140).build());
        }
        if (needsPerm) {
            String label = groupRule ? "<white>组 ID" : worldRule ? "<white>世界名" : "<white>权限节点";
            String init = groupRule ? "staff" : worldRule ? "world" : "goodchat.title.vip";
            inputs.add(DialogInput.text("perm", mm(label)).initial(init)
                    .maxLength(80).width(240).build());
        }
        inputs.add(DialogInput.text("msg", mm("<white>获得提示(可空)")).initial("")
                .maxLength(120).width(280).build());
        ActionButton ok = ActionButton.create(mm("<green>保存"), null, 120,
                DialogAction.customClick((view, audience) -> {
                    if (!player.isOnline()) return;
                    int threshold = 0;
                    if (needsNumber) {
                        String raw = text(view, "num");
                        try {
                            threshold = Math.max(1, Integer.parseInt(raw));
                        } catch (NumberFormatException ex) {
                            player.sendMessage(Texts.style("<red>阈值要填数字"));
                            titleRuleForm(player, type, titleId);
                            return;
                        }
                    }
                    String perm = needsPerm ? text(view, "perm") : "";
                    if (needsPerm && perm.isBlank()) {
                        player.sendMessage(Texts.style("<red>权限节点或组 ID 不能为空"));
                        titleRuleForm(player, type, titleId);
                        return;
                    }
                    String msg = text(view, "msg");
                    String id = "ui-" + type.toLowerCase(Locale.ROOT) + "-" + titleId.toLowerCase(Locale.ROOT)
                            + "-" + Long.toString(System.currentTimeMillis(), 36);
                    try {
                        plugin.runtime().addTitleRule(new Settings.TitleRule(id, type,
                                titleId.toLowerCase(Locale.ROOT), threshold, perm, msg));
                        player.sendMessage(Texts.style("<green>已添加条件: <yellow>" + titleId
                                + " <gray>← " + typeLabel(type) + conditionText(new Settings.TitleRule(
                                id, type, titleId, threshold, perm, msg))));
                    } catch (Exception ex) {
                        player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                    }
                    titleRulesDialog(player);
                }, ClickCallback.Options.builder().uses(1).build()));
        form(player, mm("<aqua>获取条件 · " + titleId),
                List.of(mm("<gray>类型 <aqua>" + typeLabel(type)),
                        mm("<gray>保存后写入 runtime.yml，玩家进服/发言时自动判定")),
                inputs,
                List.of(ok, ActionButton.create(mm("<gray>取消"), null, 100,
                        DialogAction.customClick((v, a) -> titleRuleTitlePick(player, type),
                                ClickCallback.Options.builder().uses(1).build()))));
    }

    private static String typeLabel(String type) {
        if (type == null) return "?";
        return switch (type.toLowerCase(Locale.ROOT)) {
            case "first_join", "first-join" -> "首次进服";
            case "join" -> "每次进服";
            case "chat_count", "chat", "messages" -> "发言数";
            case "permission", "perm" -> "拥有权限";
            case "group" -> "所在组";
            case "playtime", "playtime_minutes", "playtime-minutes" -> "游戏时长(分钟)";
            case "player_kills" -> "击杀玩家数";
            case "mob_kills" -> "击杀生物数";
            case "deaths" -> "死亡次数";
            case "experience_level" -> "经验等级";
            case "world" -> "所在世界";
            default -> type;
        };
    }

    private static String conditionText(Settings.TitleRule rule) {
        String type = rule.type() == null ? "" : rule.type().toLowerCase(Locale.ROOT);
        return switch (type) {
            case "chat_count", "chat", "messages" -> " <gray>≥ <white>" + rule.threshold() + " 条";
            case "playtime", "playtime_minutes", "playtime-minutes" -> " <gray>≥ <white>" + rule.threshold() + " 分钟";
            case "player_kills" -> " <gray>≥ <white>" + rule.threshold() + " 名玩家";
            case "mob_kills" -> " <gray>≥ <white>" + rule.threshold() + " 个生物";
            case "deaths" -> " <gray>≥ <white>" + rule.threshold() + " 次";
            case "experience_level" -> " <gray>≥ <white>Lv." + rule.threshold();
            case "world" -> " <gray>世界: " + rule.permission();
            case "group" -> " <gray>组: " + rule.permission();
            case "permission", "perm" -> " <gray>" + (rule.permission() == null || rule.permission().isBlank()
                    ? "<red>(缺权限节点)" : rule.permission());
            default -> "";
        };
    }

    public static void titleDetail(Player player, String titleId, String backQuery) {
        GoodChatPlugin plugin = GoodChatPlugin.get();
        Settings.TitleDef def = plugin.titles().available(player).get(titleId.toLowerCase(Locale.ROOT));
        if (def == null) {
            titles(player, backQuery);
            return;
        }
        List<String> equipped = plugin.titles().equipped(player);
        String tid = def.id().toLowerCase(Locale.ROOT);
        boolean on = equipped.contains(tid);
        int idx = equipped.indexOf(tid);
        List<Component> body = new ArrayList<>();
        body.add(mm("<gray>id <yellow>" + def.id()));
        body.add(mm("<gray>显示 ").append(mm(def.display())));
        if (def.hover() != null && !def.hover().isBlank()) {
            body.add(mm("<gray>悬停 ").append(mm(def.hover())));
        }
        body.add(mm(on ? "<green>已佩戴 · 顺序第 " + (idx + 1) : "<dark_gray>未佩戴"));
        body.add(mm("<gray>预览 ").append(mm(def.display())).append(mm("<white>" + player.getName())));

        List<ActionButton> buttons = new ArrayList<>();
        if (on) {
            buttons.add(btn("<yellow>卸下", "", () -> {
                plugin.titles().unequip(player, def.id());
                titleDetail(player, titleId, backQuery);
            }));
            buttons.add(btn("<white>前移", "<gray>更靠前显示", () -> {
                plugin.titles().move(player, def.id(), -1);
                titleDetail(player, titleId, backQuery);
            }));
            buttons.add(btn("<white>后移", "<gray>更靠后显示", () -> {
                plugin.titles().move(player, def.id(), 1);
                titleDetail(player, titleId, backQuery);
            }));
        } else {
            buttons.add(btn("<green>佩戴(追加)", "<gray>加到末尾，可多戴", () -> {
                try {
                    plugin.titles().equip(player, def.id());
                    player.sendMessage(Texts.style(Lang.get().get("msg.title-equip", "已装备头衔: {0}", def.id())));
                } catch (Exception ex) {
                    player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                }
                titleDetail(player, titleId, backQuery);
            }));
            buttons.add(btn("<aqua>只戴这一个", "", () -> {
                try {
                    plugin.titles().equipOnly(player, def.id());
                } catch (Exception ex) {
                    player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                }
                titleDetail(player, titleId, backQuery);
            }));
        }
        if (Perms.has(player, "goodchat.admin") || Perms.has(player, "goodchat.title.create")) {
            buttons.add(btn("<gold>编辑头衔", "<gray>改显示名/悬停", () -> editTitle(player, def.id(), backQuery)));
        }
        buttons.add(btn("<gray>返回", "", () -> titles(player, backQuery)));
        show(player, mm("<gold>头衔 · " + def.id()), body, buttons);
    }

    public static void titleOrder(Player player, String backQuery) {
        GoodChatPlugin plugin = GoodChatPlugin.get();
        List<String> equipped = plugin.titles().equipped(player);
        List<Component> body = new ArrayList<>();
        body.add(mm("<gray>当前前→后（点编号前移）"));
        for (int i = 0; i < equipped.size(); i++) {
            String id = equipped.get(i);
            Settings.TitleDef def = plugin.titles().available(player).get(id);
            body.add(mm("<white>#" + (i + 1) + " <yellow>" + id + " <gray>| ")
                    .append(mm(def == null ? id : def.display())));
        }
        if (equipped.isEmpty()) body.add(mm("<dark_gray>尚未佩戴"));
        List<ActionButton> buttons = new ArrayList<>();
        for (int i = 0; i < equipped.size(); i++) {
            String id = equipped.get(i);
            buttons.add(pickBtn(i + 1, "前移 " + id, () -> {
                plugin.titles().move(player, id, -1);
                titleOrder(player, backQuery);
            }));
        }
        buttons.add(btn("<gray>返回", "", () -> titles(player, backQuery)));
        show(player, mm("<gold>佩戴顺序"), body, buttons);
    }

    public static void editTitle(Player player, String titleId, String backQuery) {
        GoodChatPlugin plugin = GoodChatPlugin.get();
        Settings.TitleDef def = plugin.titles().available(player).get(titleId.toLowerCase(Locale.ROOT));
        String curDisp = def == null ? "" : def.display();
        String curHov = def == null || def.hover() == null ? "" : def.hover();
        ActionButton ok = ActionButton.create(mm("<green>保存"), null, 140,
                DialogAction.customClick((view, audience) -> {
                    if (!player.isOnline()) return;
                    String display = text(view, "disp");
                    String hover = text(view, "hov");
                    try {
                        plugin.titles().edit(player, titleId, display, hover);
                        player.sendMessage(Texts.style("<green>已保存头衔显示"));
                        player.sendMessage(Texts.style("<gray>预览 ").append(Texts.style(display)).append(Texts.style("<white>" + player.getName())));
                    } catch (Exception ex) {
                        player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                    }
                    titleDetail(player, titleId, backQuery);
                }, ClickCallback.Options.builder().uses(1).build()));
        form(player, mm("<gold>编辑 · " + titleId),
                List.of(mm("<gray>可改中文/彩色 MiniMessage 显示名")),
                List.of(
                        DialogInput.text("disp", mm("<white>显示名")).initial(curDisp).maxLength(128).width(300).build(),
                        DialogInput.text("hov", mm("<white>悬停")).initial(curHov).maxLength(128).width(260).build()
                ),
                List.of(ok, ActionButton.create(mm("<gray>取消"), null, 100,
                        DialogAction.customClick((v, a) -> titleDetail(player, titleId, backQuery),
                                ClickCallback.Options.builder().uses(1).build()))));
    }

    private static void titleSearch(Player player, String current) {
        ActionButton submit = ActionButton.create(mm("<aqua>搜索"), null, 120,
                DialogAction.customClick((view, audience) -> {
                    if (!player.isOnline()) return;
                    titles(player, text(view, "q"));
                }, ClickCallback.Options.builder().uses(1).build()));
        form(player, mm("<gold>搜索头衔"),
                List.of(mm("<gray>按 id 或显示名关键字")),
                List.of(DialogInput.text("q", mm("<white>关键字"))
                        .initial(current == null ? "" : current).maxLength(32).width(200).build()),
                List.of(submit, ActionButton.create(mm("<gray>取消"), null, 100,
                        DialogAction.customClick((v, a) -> titles(player, current),
                                ClickCallback.Options.builder().uses(1).build()))));
    }

    public static void createTitle(Player player) {
        String suggest = GoodChatPlugin.get().titles().nextAutoId();
        createTitle(player, "", "<gold>新头衔</gold> ", "", suggest);
    }

    public static void createTitle(Player player, String idInit, String dispInit, String hoverInit) {
        createTitle(player, idInit, dispInit, hoverInit, GoodChatPlugin.get().titles().nextAutoId());
    }

    public static void createTitle(Player player, String idInit, String dispInit, String hoverInit, String suggestId) {
        Lang lang = Lang.get();
        List<SingleOptionDialogInput.OptionEntry> modes = List.of(
                SingleOptionDialogInput.OptionEntry.create("preview", mm("<aqua>仅预览显示效果（不创建）"), true),
                SingleOptionDialogInput.OptionEntry.create("create", mm("<green>创建并装备"), false)
        );
        ActionButton ok = ActionButton.create(mm("<yellow>确定"), null, 140,
                DialogAction.customClick((view, audience) -> {
                    if (!player.isOnline() || view == null) return;
                    String mode = text(view, "mode");
                    String idRaw = text(view, "tid");
                    String id = idRaw.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_\\-]", "");
                    String display = text(view, "disp");
                    String hover = text(view, "hov");
                    String rawDisp = display;
                    if (display.isBlank()) display = "<gold>新头衔</gold> ";
                    else if (!display.contains("<") && !display.contains("&")) {
                        display = "<gold>[" + display + "]</gold> ";
                    }
                    // 仅预览：绝不写库
                    if (!"create".equalsIgnoreCase(mode)) {
                        player.sendMessage(Texts.style("<aqua>显示效果预览（未创建）: ")
                                .append(Texts.style(display))
                                .append(Texts.style("<white>" + player.getName() + "<gray>: 你好")));
                        createTitle(player, idRaw, rawDisp.isBlank() ? "<gold>新头衔</gold> " : rawDisp, hover);
                        return;
                    }
                    if (rawDisp.isBlank()) {
                        player.sendMessage(Texts.style("<red>创建失败：显示名不能为空"));
                        createTitle(player, idRaw, rawDisp, hover);
                        return;
                    }
                    try {
                        // id 空 → 自动 t1/t2…
                        String used = GoodChatPlugin.get().titles().createAndEquip(player, id, display, hover);
                        player.sendMessage(Texts.style(lang.get("msg.title-created", "已创建头衔 {0}", used)));
                        player.sendMessage(Texts.style("<gray>内部 id: <yellow>" + used
                                + " <dark_gray>（列表按钮用编号，显示名如下）"));
                        player.sendMessage(Texts.style("<gray>显示: ").append(Texts.style(display)).append(Texts.style("<white>" + player.getName())));
                    } catch (Exception ex) {
                        player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                        createTitle(player, idRaw, rawDisp, hover);
                        return;
                    }
                    titles(player, "");
                }, ClickCallback.Options.builder().uses(1).build()));
        form(player, mm("<green>创建头衔"),
                List.of(
                        mm("<gray>先选「仅预览」看彩色，确认后改选「创建并装备」"),
                        mm("<gray>id 可留空，自动生成 <yellow>" + suggestId + " <gray>（t1/t2…）"),
                        mm("<gray>显示名用中文/彩色即可，例如 <red>腐竹 <gray>或 <gold>[VIP]</gold>")
                ),
                List.of(
                        DialogInput.singleOption("mode", mm("<white>操作"), modes).width(280).build(),
                        DialogInput.text("tid", mm("<white>头衔 id（可空=自动编号）"))
                                .initial(idInit == null ? "" : idInit).maxLength(32).width(200).build(),
                        DialogInput.text("disp", mm("<white>显示名（中文/彩色）"))
                                .initial(dispInit == null || dispInit.isBlank() ? "<gold>新头衔</gold> " : dispInit)
                                .maxLength(128).width(300).build(),
                        DialogInput.text("hov", mm("<white>悬停说明")).initial(hoverInit == null ? "" : hoverInit).maxLength(128).width(260).build()
                ),
                List.of(ok, ActionButton.create(mm("<gray>取消"), null, 100,
                        DialogAction.customClick((v, a) -> titles(player, ""), ClickCallback.Options.builder().uses(1).build()))));
    }

    public static void shouts(Player player) {
        try {
            GoodChatPlugin plugin = GoodChatPlugin.get();
            List<Settings.MegaphoneDef> megas = new ArrayList<>(plugin.settings().megaphones().values());
            List<Component> body = new ArrayList<>();
            body.add(mm("<gray>点编号选择喇叭类型，再选聊天或 /title 屏幕显示"));
            for (int i = 0; i < megas.size(); i++) {
                Settings.MegaphoneDef def = megas.get(i);
                body.add(mm("<white>#" + (i + 1) + " <yellow>" + def.id() + " <gray>| ").append(mm(def.display())));
            }
            List<ActionButton> buttons = new ArrayList<>();
            for (int i = 0; i < megas.size(); i++) {
                Settings.MegaphoneDef def = megas.get(i);
                buttons.add(pickBtn(i + 1, def.id(), () -> shoutDisplayPick(player, def.id())));
            }
            buttons.add(btn("<gray>返回", "", () -> home(player)));
            show(player, mm(Lang.get().raw("ui.shout-title", "<yellow>大喇叭")), body, buttons);
        } catch (Throwable t) {
            ChestMenus.shouts(player);
        }
    }

    public static void shoutDisplayPick(Player player, String megaId) {
        List<ScreenDisplay.Mode> modes = List.of(
                ScreenDisplay.Mode.CHAT,
                ScreenDisplay.Mode.TITLE,
                ScreenDisplay.Mode.SUBTITLE,
                ScreenDisplay.Mode.ACTIONBAR,
                ScreenDisplay.Mode.CHAT_TITLE,
                ScreenDisplay.Mode.CHAT_ACTIONBAR,
                ScreenDisplay.Mode.TITLE_SUBTITLE,
                ScreenDisplay.Mode.ALL
        );
        List<Component> body = new ArrayList<>();
        body.add(mm("<gray>喇叭 <yellow>" + megaId));
        body.add(mm("<gray>点编号选择显示方式（含原版 /title）"));
        List<ActionButton> buttons = new ArrayList<>();
        for (int i = 0; i < modes.size(); i++) {
            ScreenDisplay.Mode mode = modes.get(i);
            body.add(mm("<white>#" + (i + 1) + " <aqua>" + mode.label()));
            buttons.add(pickBtn(i + 1, mode.label(), () -> shoutInput(player, megaId, mode)));
        }
        buttons.add(btn("<gray>返回", "", () -> shouts(player)));
        show(player, mm("<yellow>显示方式"), body, buttons);
    }

    public static void shoutInput(Player player, String megaId) {
        shoutInput(player, megaId, ScreenDisplay.Mode.CHAT);
    }

    public static void shoutInput(Player player, String megaId, ScreenDisplay.Mode mode) {
        ScreenDisplay.Mode use = mode == null ? ScreenDisplay.Mode.CHAT : mode;
        ActionButton submit = ActionButton.create(mm("<green>发送"), null, 120,
                DialogAction.customClick((view, audience) -> {
                    if (!player.isOnline()) return;
                    String msg = text(view, "msg");
                    player.sendMessage(Texts.style("<gray>"
                            + GoodChatPlugin.get().megaphones().shout(player, megaId, msg, use)));
                    home(player);
                }, ClickCallback.Options.builder().uses(1).build()));
        form(player, mm("<yellow>喇叭 · " + megaId),
                List.of(mm("<gray>显示: <aqua>" + use.label()), mm("<gray>输入要广播的内容")),
                List.of(DialogInput.text("msg", mm("<white>内容")).initial("").maxLength(256).width(300).build()),
                List.of(submit, ActionButton.create(mm("<gray>取消"), null, 100,
                        DialogAction.customClick((v, a) -> shoutDisplayPick(player, megaId),
                                ClickCallback.Options.builder().uses(1).build()))));
    }

    /** 界面里 @ 他人：先选在线玩家，再填内容，走正常聊天管线。 */
    public static void mentionPick(Player player) {
        GoodChatPlugin plugin = GoodChatPlugin.get();
        if (!plugin.settings().mentionEnabled()) {
            player.sendMessage(Texts.style("<red>@ 提醒已在配置中关闭"));
            home(player);
            return;
        }
        List<Player> targets = new ArrayList<>();
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (plugin.mentions().canMention(player, online)) {
                targets.add(online);
            }
        }
        List<Component> body = new ArrayList<>();
        body.add(mm("<gray>选一个玩家，下一步输入要说的话"));
        body.add(mm("<gray>发送时自动带上 <yellow>@名字 <gray>，走当前频道与违禁词检查"));
        if (targets.isEmpty()) {
            body.add(mm("<dark_gray>（现在没有其他玩家在线）"));
        }
        List<ActionButton> buttons = new ArrayList<>();
        int limit = Math.min(targets.size(), 12);
        for (int i = 0; i < limit; i++) {
            Player target = targets.get(i);
            body.add(mm("<white>#" + (i + 1) + " <gray>" + target.getName() + " → ")
                    .append(mm(plugin.nicknames().display(target, "mention"))));
            buttons.add(pickBtn(i + 1, target.getName(), () -> mentionCompose(player, target.getName())));
        }
        buttons.add(btn("<gray>返回", "", () -> home(player)));
        show(player, mm("<yellow>@ 玩家"), body, buttons);
    }

    public static void mentionCompose(Player player, String targetName) {
        ActionButton submit = ActionButton.create(mm("<green>发送"), null, 120,
                DialogAction.customClick((view, audience) -> {
                    if (!player.isOnline()) return;
                    String msg = text(view, "msg");
                    if (msg.isBlank()) {
                        mentionCompose(player, targetName);
                        return;
                    }
                    if (GoodChatPlugin.get().pipeline().handle(player, "@" + targetName + " " + msg)) {
                        player.sendMessage(Texts.style("<gray>已 @ <yellow>" + targetName));
                    }
                    home(player);
                }, ClickCallback.Options.builder().uses(1).build()));
        form(player, mm("<yellow>@ " + targetName),
                List.of(mm("<gray>发给 <white>" + targetName + " <gray>并提醒他")),
                List.of(DialogInput.text("msg", mm("<white>内容")).initial("").maxLength(220).width(320).build()),
                List.of(submit, ActionButton.create(mm("<gray>换人"), null, 100,
                        DialogAction.customClick((v, a) -> mentionPick(player),
                                ClickCallback.Options.builder().uses(1).build()))));
    }

    public static void mentionDisplayPick(Player player) {
        GoodChatPlugin plugin = GoodChatPlugin.get();
        List<ScreenDisplay.Mode> modes = List.of(
                ScreenDisplay.Mode.CHAT,
                ScreenDisplay.Mode.TITLE,
                ScreenDisplay.Mode.SUBTITLE,
                ScreenDisplay.Mode.ACTIONBAR,
                ScreenDisplay.Mode.CHAT_TITLE,
                ScreenDisplay.Mode.CHAT_ACTIONBAR,
                ScreenDisplay.Mode.ALL
        );
        ScreenDisplay.Mode cur = plugin.displayPrefs() == null
                ? ScreenDisplay.Mode.parse(plugin.settings().mentionDisplay())
                : plugin.displayPrefs().mentionMode(player);
        List<Component> body = new ArrayList<>();
        body.add(mm("<gray>被 @ 时如何提醒（Minecraft /title）"));
        body.add(mm("<gray>当前 <aqua>" + cur.label()));
        List<ActionButton> buttons = new ArrayList<>();
        for (int i = 0; i < modes.size(); i++) {
            ScreenDisplay.Mode mode = modes.get(i);
            body.add(mm("<white>#" + (i + 1) + " <aqua>" + mode.label()));
            buttons.add(pickBtn(i + 1, mode.label(), () -> {
                if (plugin.displayPrefs() != null) {
                    plugin.displayPrefs().setMentionMode(player, mode);
                }
                player.sendMessage(Texts.style("<green>@提醒已设为: " + mode.label()));
                home(player);
            }));
        }
        buttons.add(btn("<gray>返回", "", () -> home(player)));
        show(player, mm("<yellow>@提醒方式"), body, buttons);
    }

    public static void mutes(Player player) {
        try {
            mutes0(player);
        } catch (Throwable t) {
            ChestMenus.mutes(player);
        }
    }

    private static void mutes0(Player player) {
        Lang lang = Lang.get();
        GoodChatPlugin plugin = GoodChatPlugin.get();
        List<UUID> muted = new ArrayList<>(plugin.mutes().list(player));
        List<Component> body = new ArrayList<>();
        body.add(mm(lang.get("ui.mute-count", "<gray>已屏蔽 {0} 人", muted.size())));
        body.add(mm("<gray>点编号取消屏蔽"));
        int limit = Math.min(muted.size(), 12);
        for (int i = 0; i < limit; i++) {
            UUID id = muted.get(i);
            Player online = Bukkit.getPlayer(id);
            String name = online != null ? online.getName() : Bukkit.getOfflinePlayer(id).getName();
            if (name == null || name.isBlank()) name = id.toString().substring(0, 8);
            body.add(mm("<white>#" + (i + 1) + " <yellow>" + name));
        }
        List<ActionButton> buttons = new ArrayList<>();
        for (int i = 0; i < limit; i++) {
            UUID targetId = muted.get(i);
            String name = Bukkit.getOfflinePlayer(targetId).getName();
            String label = name == null ? targetId.toString().substring(0, 8) : name;
            buttons.add(pickBtn(i + 1, "取消屏蔽 " + label, () -> {
                plugin.mutes().unmute(player, targetId);
                player.sendMessage(Texts.style(lang.get("msg.unmuted", "已取消屏蔽 {0}", label)));
                mutes(player);
            }));
        }
        buttons.add(btn("<yellow>屏蔽玩家", "<gray>输入在线名", () -> muteAdd(player)));
        buttons.add(btn("<gray>返回", "", () -> home(player)));
        show(player, mm(lang.raw("ui.mute-title", "<red>屏蔽")), body, buttons);
    }

    private static void muteAdd(Player player) {
        ActionButton submit = ActionButton.create(mm("<red>屏蔽"), null, 120,
                DialogAction.customClick((view, audience) -> {
                    if (!player.isOnline()) return;
                    String name = text(view, "name");
                    Player target = Bukkit.getPlayerExact(name);
                    if (target == null) {
                        player.sendMessage(Texts.style(Lang.get().raw("msg.player-offline", "玩家不在线")));
                        mutes(player);
                        return;
                    }
                    try {
                        GoodChatPlugin.get().mutes().mute(player, target.getUniqueId());
                        player.sendMessage(Texts.style(Lang.get().get("msg.muted", "已屏蔽 {0}", target.getName())));
                    } catch (Exception ex) {
                        player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                    }
                    mutes(player);
                }, ClickCallback.Options.builder().uses(1).build()));
        form(player, mm("<yellow>屏蔽玩家"),
                List.of(mm("<gray>输入在线玩家名")),
                List.of(DialogInput.text("name", mm("<white>玩家名")).initial("").maxLength(16).width(200).build()),
                List.of(submit, ActionButton.create(mm("<gray>取消"), null, 100,
                        DialogAction.customClick((v, a) -> mutes(player), ClickCallback.Options.builder().uses(1).build()))));
    }

    private static void nickDialog(Player player) {
        GoodChatPlugin plugin = GoodChatPlugin.get();
        String cur = plugin.nicknames().display(player);
        ActionButton save = ActionButton.create(mm("<green>保存"), null, 120,
                DialogAction.customClick((view, audience) -> {
                    if (!player.isOnline()) return;
                    try {
                        plugin.nicknames().set(player, text(view, "nick"));
                        player.sendMessage(Texts.style("<green>昵称已更新: " + plugin.nicknames().display(player)));
                    } catch (Exception ex) {
                        player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                    }
                    home(player);
                }, ClickCallback.Options.builder().uses(1).build()));
        ActionButton clear = ActionButton.create(mm("<red>清除"), null, 100,
                DialogAction.customClick((v, a) -> {
                    try {
                        plugin.nicknames().set(player, "clear");
                        player.sendMessage(Texts.style("<gray>已恢复真实名"));
                    } catch (Exception ex) {
                        player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                    }
                    home(player);
                }, ClickCallback.Options.builder().uses(1).build()));
        form(player, mm("<white>改昵称"),
                List.of(mm("<gray>当前 <yellow>" + cur), mm("<gray>支持 MiniMessage（若已开启）")),
                List.of(DialogInput.text("nick", mm("<white>新昵称")).initial(cur.equals(player.getName()) ? "" : cur)
                        .maxLength(plugin.settings().nicknameMax()).width(280).build()),
                List.of(save, clear, ActionButton.create(mm("<gray>返回"), null, 100,
                        DialogAction.customClick((v, a) -> home(player), ClickCallback.Options.builder().uses(1).build()))));
    }

    private static void historyDialog(Player player) {
        GoodChatPlugin plugin = GoodChatPlugin.get();
        String ch = plugin.channels().active(player);
        if (plugin.runtime() != null && plugin.runtime().isListenDenied(ch, player.getUniqueId())) {
            show(player, mm("<aqua>聊天记录"), List.of(mm("<red>该频道的收听已被管理员限制")),
                    List.of(btn("<gray>返回", "", () -> home(player))));
            return;
        }
        var rows = plugin.storage().history(ch, 12);
        List<Component> body = new ArrayList<>();
        body.add(mm("<gray>主频道 <yellow>" + ch));
        if (rows.isEmpty()) {
            body.add(mm("<dark_gray>（暂无记录）"));
        } else {
            for (var r : rows) {
                body.add(Component.text(r.sender() + ": ", net.kyori.adventure.text.format.NamedTextColor.DARK_GRAY)
                        .append(Component.text(r.message(), net.kyori.adventure.text.format.NamedTextColor.WHITE)));
            }
        }
        show(player, mm("<aqua>聊天记录"), body, List.of(btn("<gray>返回", "", () -> home(player))));
    }

    private static void reportDialog(Player player) {
        GoodChatPlugin plugin = GoodChatPlugin.get();
        ActionButton send = ActionButton.create(mm("<red>提交举报"), null, 140,
                DialogAction.customClick((view, audience) -> {
                    if (!player.isOnline()) return;
                    String target = text(view, "who");
                    String reason = text(view, "why");
                    if (target.isBlank()) {
                        player.sendMessage(Texts.style("<red>请填写玩家名"));
                        reportDialog(player);
                        return;
                    }
                    try {
                        if (target.equalsIgnoreCase(player.getName())) {
                            confirmSelfReport(player, reason);
                            return;
                        }
                        plugin.reports().report(player, target, reason.isBlank() ? "未填写理由" : reason);
                    } catch (Exception ex) {
                        player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                    }
                    home(player);
                }, ClickCallback.Options.builder().uses(1).build()));
        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(send);
        if (Perms.has(player, "goodchat.report.list")) {
            buttons.add(btn("<gray>最近举报", "<gray>查看已记录举报", () -> reportsDialog(player)));
        }
        buttons.add(ActionButton.create(mm("<gray>取消"), null, 100,
                DialogAction.customClick((v, a) -> home(player), ClickCallback.Options.builder().uses(1).build())));
        form(player, mm("<red>举报"),
                List.of(mm("<gray>填写被举报玩家与理由"), mm("<dark_gray>提交后会存入数据库，管理员可查")),
                List.of(
                        DialogInput.text("who", mm("<white>玩家名")).initial("").maxLength(16).width(200).build(),
                        DialogInput.text("why", mm("<white>理由")).initial("").maxLength(120).width(300).build()
                ),
                buttons);
    }

    private static void confirmSelfReport(Player player, String reason) {
        show(player, mm("<red>确认举报自己"),
                List.of(mm("<yellow>被举报玩家是你自己：<white>" + player.getName()),
                        mm("<gray>理由：<white>" + (reason.isBlank() ? "未填写理由" : reason)),
                        mm("<red>确认后才会提交举报。")),
                List.of(btn("<red>确认提交", "", () -> {
                            GoodChatPlugin.get().reports().report(player, player.getName(), reason);
                            home(player);
                        }),
                        btn("<gray>返回", "", () -> reportDialog(player))));
    }

    private static void friendDialog(Player player) {
        var storage = GoodChatPlugin.get().storage();
        List<Component> body = new ArrayList<>();
        body.add(mm("<gray>好友：" + friendNames(storage.friends(player.getUniqueId()))));
        body.add(mm("<yellow>待处理申请：" + friendNames(storage.friendRequests(player.getUniqueId()))));
        List<ActionButton> buttons = new ArrayList<>();
        for (String action : List.of("add", "accept", "deny", "remove")) {
            buttons.add(btn("<aqua>" + switch (action) {
                case "add" -> "申请"; case "accept" -> "接受"; case "deny" -> "拒绝"; default -> "删除";
            }, "", () -> friendInput(player, action)));
        }
        buttons.add(btn("<gray>返回", "", () -> home(player)));
        show(player, mm("<aqua>好友"), body, buttons);
    }

    private static String friendNames(java.util.Set<java.util.UUID> ids) {
        if (ids.isEmpty()) return "无";
        return ids.stream().map(org.bukkit.Bukkit::getOfflinePlayer)
                .map(p -> p.getName() == null ? p.getUniqueId().toString() : p.getName())
                .sorted().collect(java.util.stream.Collectors.joining(", "));
    }

    private static void friendInput(Player player, String action) {
        form(player, mm("<aqua>好友操作"), List.of(mm("<gray>输入玩家名")),
                List.of(DialogInput.text("who", mm("<white>玩家名")).initial("").maxLength(16).width(200).build()),
                List.of(ActionButton.create(mm("<green>确定"), null, 120,
                                DialogAction.customClick((view, audience) -> {
                                    String who = text(view, "who").trim();
                                    if (!who.isBlank()) player.performCommand("friend " + action + " " + who);
                                    friendDialog(player);
                                }, ClickCallback.Options.builder().uses(1).build())),
                                btn("<gray>返回", "", () -> friendDialog(player))));
    }

    private static void mailDialog(Player player) {
        var storage = GoodChatPlugin.get().storage();
        List<Component> body = new ArrayList<>();
        body.add(mm("<gray>未读：<yellow>" + storage.unreadMail(player.getUniqueId())));
        List<ActionButton> buttons = new ArrayList<>();
        for (var row : storage.mail(player.getUniqueId(), 10)) {
            String preview = row.message().length() > 35 ? row.message().substring(0, 35) + "..." : row.message();
            Component label = Component.text("#" + row.id() + " " + row.sender(),
                    row.read() ? net.kyori.adventure.text.format.NamedTextColor.GRAY
                            : net.kyori.adventure.text.format.NamedTextColor.YELLOW);
            buttons.add(ActionButton.create(label,
                    Component.text(preview), 200,
                    DialogAction.customClick((v, a) -> mailDetail(player, row.id()),
                            ClickCallback.Options.builder().uses(1).build())));
        }
        if (player.isOp() || Perms.has(player, "goodchat.mail.staff")) buttons.add(btn("<green>发送消息", "", () -> mailInput(player)));
        buttons.add(btn("<gray>返回", "", () -> home(player)));
        show(player, mm("<aqua>消息盒子"), body, buttons);
    }

    private static void mailDetail(Player player, long id) {
        var storage = GoodChatPlugin.get().storage();
        var row = storage.mail(player.getUniqueId(), 100).stream().filter(m -> m.id() == id).findFirst().orElse(null);
        if (row == null) { mailDialog(player); return; }
        storage.readMail(player.getUniqueId(), id);
        show(player, mm("<aqua>消息 #" + id),
                List.of(mm("<gray>来自：").append(Component.text(row.sender(), net.kyori.adventure.text.format.NamedTextColor.WHITE)),
                        Component.text(row.message())),
                List.of(btn("<gray>返回", "", () -> mailDialog(player))));
    }

    private static void mailInput(Player player) {
        form(player, mm("<aqua>发送消息"), List.of(mm("<gray>仅 OP/管理员可发送消息盒子")),
                List.of(DialogInput.text("who", mm("<white>玩家名")).initial("").maxLength(16).width(200).build(),
                        DialogInput.text("body", mm("<white>消息")).initial("").maxLength(1000).width(300).build()),
                List.of(ActionButton.create(mm("<green>发送"), null, 120,
                                DialogAction.customClick((view, audience) -> {
                                    String who = text(view, "who").trim();
                                    String body = text(view, "body").trim();
                                    if (!who.isBlank() && !body.isBlank()) player.performCommand("mail send " + who + " " + body);
                                    mailDialog(player);
                                }, ClickCallback.Options.builder().uses(1).build())),
                        btn("<gray>返回", "", () -> mailDialog(player))));
    }

    /** 管理员查看最近举报（来自数据库）。 */
    public static void reportsDialog(Player player) {
        GoodChatPlugin plugin = GoodChatPlugin.get();
        if (!Perms.has(player, "goodchat.report.list")) {
            player.sendMessage(Texts.style(Lang.get().raw("msg.no-permission", "没有权限")));
            home(player);
            return;
        }
        List<Storage.ReportRow> rows = plugin.storage().reports(8);
        List<Component> body = new ArrayList<>();
        body.add(mm("<gray>累计举报 <white>" + plugin.storage().countReports() + " <gray>条，显示最近 " + rows.size() + " 条"));
        java.time.format.DateTimeFormatter fmt = java.time.format.DateTimeFormatter.ofPattern("MM-dd HH:mm");
        for (Storage.ReportRow row : rows) {
            String time = java.time.LocalDateTime.ofInstant(
                            java.time.Instant.ofEpochMilli(row.time()), java.time.ZoneId.systemDefault())
                    .format(fmt);
            String reason = row.reason() == null ? "" : row.reason();
            if (reason.length() > 40) reason = reason.substring(0, 40) + "…";
            body.add(Component.text(time + " ", net.kyori.adventure.text.format.NamedTextColor.DARK_GRAY)
                    .append(Component.text(row.reporter(), net.kyori.adventure.text.format.NamedTextColor.WHITE))
                    .append(Component.text(" → ", net.kyori.adventure.text.format.NamedTextColor.GRAY))
                    .append(Component.text(row.target(), net.kyori.adventure.text.format.NamedTextColor.WHITE))
                    .append(Component.text(": " + reason, net.kyori.adventure.text.format.NamedTextColor.GRAY)));
        }
        if (rows.isEmpty()) body.add(mm("<dark_gray>（还没有举报记录）"));
        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(btn("<gray>返回举报", "", () -> reportDialog(player)));
        buttons.add(btn("<gray>返回主页", "", () -> home(player)));
        show(player, mm("<red>举报记录"), body, buttons);
    }

    private static void welcomeDialog(Player player) {
        GoodChatPlugin plugin = GoodChatPlugin.get();
        if (plugin.runtime() == null || !plugin.runtime().canEditWelcome()) {
            player.sendMessage(Texts.style("<red>欢迎文本已锁定或不可编辑"));
            home(player);
            return;
        }
        List<String> lines = plugin.runtime().effectiveWelcomeLines();
        List<Component> body = new ArrayList<>();
        body.add(mm("<gray>当前共 " + lines.size() + " 行（点预览可对自己发送）"));
        int showN = Math.min(lines.size(), 8);
        for (int i = 0; i < showN; i++) {
            body.add(mm("<white>#" + (i + 1) + " ").append(mm(lines.get(i))));
        }
        if (lines.size() > showN) body.add(mm("<dark_gray>…还有 " + (lines.size() - showN) + " 行"));
        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(btn("<green>追加一行", "", () -> welcomeAdd(player)));
        buttons.add(btn("<aqua>预览", "", () -> {
            for (String line : lines) {
                String out = line
                        .replace("%player%", player.getName())
                        .replace("%nickname%", plugin.nicknames().display(player));
                player.sendMessage(Texts.style(out));
            }
            welcomeDialog(player);
        }));
        buttons.add(btn("<red>清空", "", () -> {
            try {
                plugin.runtime().clearWelcome();
                player.sendMessage(Texts.style("<gray>已清空欢迎文本"));
            } catch (Exception ex) {
                player.sendMessage(Texts.style("<red>" + ex.getMessage()));
            }
            welcomeDialog(player);
        }));
        buttons.add(btn("<yellow>重置为配置", "", () -> {
            try {
                plugin.runtime().resetWelcomeToConfig();
                player.sendMessage(Texts.style("<gray>已恢复 config.yml 欢迎文本"));
            } catch (Exception ex) {
                player.sendMessage(Texts.style("<red>" + ex.getMessage()));
            }
            welcomeDialog(player);
        }));
        buttons.add(btn("<gray>返回", "", () -> home(player)));
        show(player, mm("<green>欢迎文本"), body, buttons);
    }

    private static void welcomeAdd(Player player) {
        GoodChatPlugin plugin = GoodChatPlugin.get();
        ActionButton ok = ActionButton.create(mm("<green>追加"), null, 120,
                DialogAction.customClick((view, audience) -> {
                    if (!player.isOnline()) return;
                    String line = text(view, "line");
                    if (line.isBlank()) {
                        welcomeDialog(player);
                        return;
                    }
                    try {
                        plugin.runtime().addWelcomeLine(line);
                        player.sendMessage(Texts.style("<green>已追加欢迎行"));
                    } catch (Exception ex) {
                        player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                    }
                    welcomeDialog(player);
                }, ClickCallback.Options.builder().uses(1).build()));
        form(player, mm("<green>追加欢迎行"),
                List.of(mm("<gray>可用 %player% %nickname% 等占位")),
                List.of(DialogInput.text("line", mm("<white>内容")).initial("").maxLength(256).width(300).build()),
                List.of(ok, ActionButton.create(mm("<gray>取消"), null, 100,
                        DialogAction.customClick((v, a) -> welcomeDialog(player), ClickCallback.Options.builder().uses(1).build()))));
    }

    private static void scheduleDialog(Player player) {
        GoodChatPlugin plugin = GoodChatPlugin.get();
        if (plugin.runtime() == null || !plugin.runtime().canEditScheduled()) {
            player.sendMessage(Texts.style("<red>定时消息已锁定或不可编辑"));
            home(player);
            return;
        }
        var list = plugin.runtime().effectiveScheduledMessages();
        List<Component> body = new ArrayList<>();
        body.add(mm("<gray>共 " + list.size() + " 条；点编号删除"));
        int limit = Math.min(list.size(), 10);
        for (int i = 0; i < limit; i++) {
            var m = list.get(i);
            String sample = m.lines() == null || m.lines().isEmpty() ? "" : m.lines().get(0);
            String disp = m.display() == null || m.display().isBlank() ? "chat" : m.display();
            body.add(mm("<white>#" + (i + 1) + " <yellow>" + m.id()
                    + " <gray>每" + m.intervalSeconds() + "s · " + disp + " | ").append(mm(sample)));        }
        List<ActionButton> buttons = new ArrayList<>();
        for (int i = 0; i < limit; i++) {
            String id = list.get(i).id();
            buttons.add(pickBtn(i + 1, "删除 " + id, () -> {
                try {
                    plugin.runtime().removeScheduled(id);
                    player.sendMessage(Texts.style("<gray>已删除定时 " + id));
                } catch (Exception ex) {
                    player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                }
                scheduleDialog(player);
            }));
        }
        buttons.add(btn("<green>添加", "<gray>可选聊天 / /title 显示", () -> scheduleDisplayPick(player)));
        buttons.add(btn("<aqua>预览首条", "", () -> {
            if (list.isEmpty()) {
                player.sendMessage(Texts.style("<dark_gray>没有定时消息"));
            } else {
                var m = list.get(0);
                String prefix = m.prefix() == null ? "" : m.prefix();
                for (String line : m.lines()) {
                    player.sendMessage(Texts.style(prefix + line));
                }
            }
            scheduleDialog(player);
        }));
        buttons.add(btn("<yellow>重置为配置", "", () -> {
            try {
                plugin.runtime().resetScheduledToConfig();
                player.sendMessage(Texts.style("<gray>已恢复 config 定时消息"));
            } catch (Exception ex) {
                player.sendMessage(Texts.style("<red>" + ex.getMessage()));
            }
            scheduleDialog(player);
        }));
        buttons.add(btn("<gray>返回", "", () -> home(player)));
        show(player, mm("<green>定时消息"), body, buttons);
    }

    /** 定时消息：先选显示方式（聊天 / 原版 /title），再填表单。 */
    private static void scheduleDisplayPick(Player player) {
        List<ScreenDisplay.Mode> modes = List.of(
                ScreenDisplay.Mode.CHAT,
                ScreenDisplay.Mode.TITLE,
                ScreenDisplay.Mode.SUBTITLE,
                ScreenDisplay.Mode.ACTIONBAR,
                ScreenDisplay.Mode.CHAT_TITLE,
                ScreenDisplay.Mode.CHAT_ACTIONBAR,
                ScreenDisplay.Mode.TITLE_SUBTITLE,
                ScreenDisplay.Mode.ALL
        );
        List<Component> body = new ArrayList<>();
        body.add(mm("<gray>定时消息的显示方式（含原版 /title）"));
        List<ActionButton> buttons = new ArrayList<>();
        for (int i = 0; i < modes.size(); i++) {
            ScreenDisplay.Mode mode = modes.get(i);
            body.add(mm("<white>#" + (i + 1) + " <aqua>" + mode.label()));
            buttons.add(pickBtn(i + 1, mode.label(), () -> scheduleAdd(player, mode)));
        }
        buttons.add(btn("<gray>返回", "", () -> scheduleDialog(player)));
        show(player, mm("<green>定时消息 · 显示方式"), body, buttons);
    }

    private static void scheduleAdd(Player player, ScreenDisplay.Mode mode) {
        GoodChatPlugin plugin = GoodChatPlugin.get();
        ScreenDisplay.Mode use = mode == null ? ScreenDisplay.Mode.CHAT : mode;
        ActionButton ok = ActionButton.create(mm("<green>添加"), null, 120,
                DialogAction.customClick((view, audience) -> {
                    if (!player.isOnline()) return;
                    String id = text(view, "id");
                    String intervalRaw = text(view, "sec");
                    String line = text(view, "line");
                    int sec = 60;
                    try {
                        if (!intervalRaw.isBlank()) sec = Integer.parseInt(intervalRaw);
                    } catch (NumberFormatException ignored) {
                    }
                    if (line.isBlank()) {
                        player.sendMessage(Texts.style("<red>内容不能为空"));
                        scheduleAdd(player, use);
                        return;
                    }
                    try {
                        plugin.runtime().addScheduledSimple(id, sec, line,
                                use.name().toLowerCase(Locale.ROOT));
                        player.sendMessage(Texts.style("<green>已添加定时消息 · " + use.label()));
                    } catch (Exception ex) {
                        player.sendMessage(Texts.style("<red>" + ex.getMessage()));
                    }
                    scheduleDialog(player);
                }, ClickCallback.Options.builder().uses(1).build()));
        form(player, mm("<green>添加定时消息"),
                List.of(mm("<gray>id 可留空；间隔秒数建议 ≥10"), mm("<gray>显示: <aqua>" + use.label())),
                List.of(
                        DialogInput.text("id", mm("<white>id")).initial("").maxLength(32).width(160).build(),
                        DialogInput.text("sec", mm("<white>间隔秒")).initial("60").maxLength(6).width(80).build(),
                        DialogInput.text("line", mm("<white>内容")).initial("").maxLength(256).width(300).build()
                ),
                List.of(ok, ActionButton.create(mm("<gray>取消"), null, 100,
                        DialogAction.customClick((v, a) -> scheduleDisplayPick(player),
                                ClickCallback.Options.builder().uses(1).build()))));
    }

    private static void scheduleAdd(Player player) {
        scheduleAdd(player, ScreenDisplay.Mode.CHAT);
    }

    private static void filterDialog(Player player) {
        GoodChatPlugin plugin = GoodChatPlugin.get();
        boolean enabled = plugin.settings().filterEnabled();
        List<String> words = new ArrayList<>(plugin.storage().extraFilterWords());
        List<Component> body = new ArrayList<>();
        body.add(mm("<gray>系统: " + (enabled ? "<green>开" : "<red>关") + " <gray>· 动作 "
                + plugin.settings().filterAction()));
        if (!enabled) {
            body.add(mm("<dark_gray>filter.enabled: false 时不拦截、不计数、不处置；只能查看"));
            show(player, mm("<light_purple>违禁词"), body,
                    List.of(btn("<gray>返回", "", () -> home(player))));
            return;
        }
        body.add(mm("<gray>OP 禁止发违禁词: "
                + (plugin.settings().filterOpStrict() ? "<green>开 <gray>(OP 也会被过滤)" : "<yellow>关 <gray>(OP 可随便发)")));
        if (plugin.settings().filterViolationsEnabled()) {
            body.add(mm("<gray>违规处置: <white>" + plugin.settings().filterViolationWindowSeconds() + "s <gray>内第 <white>"
                    + plugin.settings().filterViolationThreshold() + " <gray>次 → <yellow>/"
                    + plugin.settings().filterViolationCommand()));
        } else {
            body.add(mm("<gray>违规处置: <dark_gray>关"));
        }
        boolean locked = plugin.wordFilter().configurationLocked();
        body.add(mm(locked ? "<yellow>违禁词配置已锁定（filter.fixed: true）" : "<gray>点编号移除数据库词"));
        int limit = Math.min(words.size(), 8);
        for (int i = 0; i < limit; i++) {
            body.add(mm("<white>#" + (i + 1) + " <yellow>" + words.get(i)));
        }
        if (words.isEmpty()) body.add(mm("<dark_gray>（数据库暂无额外词）"));
        if (locked) {
            show(player, mm("<light_purple>违禁词"), body, List.of(btn("<gray>返回", "", () -> home(player))));
            return;
        }
        List<ActionButton> buttons = new ArrayList<>();
        for (int i = 0; i < limit; i++) {
            String w = words.get(i);
            buttons.add(pickBtn(i + 1, "移除 " + w, () -> {
                if (plugin.wordFilter().configurationLocked()) { filterDialog(player); return; }
                plugin.storage().removeFilterWord(w);
                player.sendMessage(Texts.style("<gray>已移除: " + w));
                filterDialog(player);
            }));
        }
        buttons.add(btn("<green>添加词", "", () -> filterAdd(player)));
        buttons.add(btn(plugin.settings().filterOpStrict() ? "<yellow>允许 OP 绕过" : "<green>OP 也禁止",
                "<gray>切换 op-strict", () -> {
                    if (plugin.wordFilter().configurationLocked()) { filterDialog(player); return; }
                    boolean on = !plugin.settings().filterOpStrict();
                    plugin.settings().setFilterOpStrict(on);
                    plugin.getConfig().set("filter.op-strict", on);
                    plugin.saveConfig();
                    player.sendMessage(Texts.style(on
                            ? "<green>OP 禁止发违禁词: 开（OP 也会被过滤）"
                            : "<yellow>OP 禁止发违禁词: 关（OP 可随便发）"));
                    filterDialog(player);
                }));
        buttons.add(btn("<gray>清空我的违规计数", "", () -> {
            plugin.violations().reset(player.getUniqueId());
            player.sendMessage(Texts.style("<gray>已清空你的违规计数"));
            filterDialog(player);
        }));
        buttons.add(btn("<gray>返回", "", () -> home(player)));
        show(player, mm("<light_purple>违禁词"), body, buttons);
    }

    private static void filterAdd(Player player) {
        GoodChatPlugin plugin = GoodChatPlugin.get();
        ActionButton ok = ActionButton.create(mm("<green>添加"), null, 120,
                DialogAction.customClick((view, audience) -> {
                    if (!player.isOnline()) return;
                    if (plugin.wordFilter().configurationLocked()) { filterDialog(player); return; }
                    String w = text(view, "word");
                    if (!w.isBlank()) {
                        plugin.storage().addFilterWord(w);
                        player.sendMessage(Texts.style("<green>已添加: " + w));
                    }
                    filterDialog(player);
                }, ClickCallback.Options.builder().uses(1).build()));
        form(player, mm("<light_purple>添加违禁词"),
                List.of(mm("<gray>写入数据库，立即生效")),
                List.of(DialogInput.text("word", mm("<white>词")).initial("").maxLength(64).width(200).build()),
                List.of(ok, ActionButton.create(mm("<gray>取消"), null, 100,
                        DialogAction.customClick((v, a) -> filterDialog(player), ClickCallback.Options.builder().uses(1).build()))));
    }

    private static String text(DialogResponseView view, String key) {
        if (view == null) return "";
        String v = view.getText(key);
        return v == null ? "" : v.trim();
    }

    private static String empty(String v, String d) {
        return v == null || v.isBlank() ? d : v;
    }

    private static Component mm(String mini) {
        return Texts.style(mini == null ? "" : mini);
    }

    /** 固定菜单按钮：完整中文 + 彩色。 */
    private static ActionButton btn(String titleMini, String tipMini, Runnable action) {
        return ActionButton.create(
                mm(titleMini),
                tipMini == null || tipMini.isBlank() ? null : mm(tipMini),
                160,
                DialogAction.customClick((view, audience) -> action.run(),
                        ClickCallback.Options.builder().uses(1).build()));
    }

    /**
     * 动态条目选择：按钮标签只用 #N（ASCII），说明放 tip（纯短文，避免 [] MiniMessage）。
     */
    private static ActionButton pickBtn(int num, String tipPlain, Runnable action) {
        String tip = tipPlain == null ? "" : tipPlain.replace('[', '(').replace(']', ')');
        return ActionButton.create(
                Component.text("#" + num),
                tip.isBlank() ? null : mm("<gray>" + tip),
                100,
                DialogAction.customClick((view, audience) -> action.run(),
                        ClickCallback.Options.builder().uses(1).build()));
    }

    private static void show(Player player, Component title, List<Component> bodyLines, List<ActionButton> buttons) {
        List<DialogBody> body = new ArrayList<>();
        for (Component line : bodyLines) {
            if (line != null) body.add(DialogBody.plainMessage(line));
        }
        if (body.isEmpty()) {
            body.add(DialogBody.plainMessage(mm("<dark_gray> ")));
        }
        ActionButton close = ActionButton.create(mm("<gray>关闭"), null, 100, null);
        List<ActionButton> safeButtons = buttons == null || buttons.isEmpty()
                ? List.of(btn("<gray>返回", "", () -> home(player)))
                : buttons;
        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(title)
                        .canCloseWithEscape(true)
                        .body(body)
                        .build())
                .type(DialogType.multiAction(safeButtons, close, 3)));
        player.showDialog(dialog);
    }

    private static void form(Player player, Component title, List<Component> bodyLines,
                             List<DialogInput> inputs, List<ActionButton> actions) {
        List<DialogBody> body = new ArrayList<>();
        for (Component line : bodyLines) {
            if (line != null) body.add(DialogBody.plainMessage(line));
        }
        ActionButton close = ActionButton.create(mm("<gray>关闭"), null, 100, null);
        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(title)
                        .canCloseWithEscape(true)
                        .body(body)
                        .inputs(inputs)
                        .build())
                .type(DialogType.multiAction(actions, close, 1)));
        player.showDialog(dialog);
    }
}
