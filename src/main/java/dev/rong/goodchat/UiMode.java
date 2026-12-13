package dev.rong.goodchat;

import org.bukkit.entity.Player;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class UiMode {
    private static final Map<UUID, Boolean> CHEST = new ConcurrentHashMap<>();

    private UiMode() {
    }

    public static boolean useDialog(Player player) {
        if (!Versions.dialog()) {
            return false;
        }
        GoodChatPlugin plugin = GoodChatPlugin.get();
        if (plugin != null && !plugin.settings().preferDialog()) {
            return false;
        }
        return !CHEST.getOrDefault(player.getUniqueId(), false);
    }

    public static boolean canToggle(Player player) {
        return Versions.dialog();
    }

    public static void setChest(Player player, boolean chest) {
        if (!Versions.dialog()) {
            CHEST.remove(player.getUniqueId());
            return;
        }
        if (chest) {
            CHEST.put(player.getUniqueId(), true);
        } else {
            CHEST.remove(player.getUniqueId());
        }
        GoodChatPlugin plugin = GoodChatPlugin.get();
        if (plugin != null && plugin.storage() != null) {
            plugin.storage().setUiChest(player.getUniqueId(), chest);
        }
    }

    public static void toggle(Player player) {
        if (!canToggle(player)) {
            return;
        }
        setChest(player, useDialog(player));
    }

    public static Map<UUID, Boolean> store() {
        return Map.copyOf(CHEST);
    }

    public static String switchLabel(boolean currentlyDialog) {
        Lang lang = Lang.get();
        if (currentlyDialog) {
            return lang.raw("ui.switch-chest", "<yellow>切换为箱子 UI");
        }
        return lang.raw("ui.switch-dialog", "<aqua>切换为 Dialog UI");
    }

    public static void loadPref(UUID id, String value) {
        if (value == null) {
            return;
        }
        String v = value.toLowerCase(Locale.ROOT);
        if (v.equals("chest") || v.equals("true") || v.equals("箱子")) {
            CHEST.put(id, true);
        } else {
            CHEST.remove(id);
        }
    }
}
