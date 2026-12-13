package dev.rong.goodchat;

import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 简易（默认）/ 复杂模式。 */
public final class PlayerMode {
    private static final Map<UUID, Boolean> COMPLEX = new ConcurrentHashMap<>();

    private PlayerMode() {
    }

    public static boolean simple(Player player) {
        return !COMPLEX.getOrDefault(player.getUniqueId(), false);
    }

    public static boolean complex(Player player) {
        return !simple(player);
    }

    public static void setComplex(Player player, boolean complex) {
        if (complex) {
            COMPLEX.put(player.getUniqueId(), true);
        } else {
            COMPLEX.remove(player.getUniqueId());
        }
        GoodChatPlugin plugin = GoodChatPlugin.get();
        if (plugin != null && plugin.storage() != null) {
            plugin.storage().setComplexMode(player.getUniqueId(), complex);
        }
    }

    public static void toggle(Player player) {
        setComplex(player, simple(player));
    }

    public static void loadPref(UUID id, boolean complex) {
        if (complex) {
            COMPLEX.put(id, true);
        } else {
            COMPLEX.remove(id);
        }
    }

    public static String simpleLabel() {
        return Lang.get().raw("ui.mode-simple", "<green>简易模式");
    }

    public static String complexLabel() {
        return Lang.get().raw("ui.mode-complex", "<yellow>复杂模式");
    }
}
