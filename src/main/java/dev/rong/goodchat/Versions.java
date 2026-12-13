package dev.rong.goodchat;

import org.bukkit.Bukkit;

public final class Versions {
    private Versions() {
    }

    public static boolean dialog() {
        return dialog(Bukkit.getBukkitVersion());
    }

    public static boolean dialog(String bukkitVersion) {
        int[] version = minecraft(bukkitVersion);
        if (version[0] != 1) {
            return version[0] > 1;
        }
        if (version[1] != 21) {
            return version[1] > 21;
        }
        return version[2] >= 8;
    }

    static int[] minecraft(String raw) {
        String text = raw == null ? "" : raw;
        int dash = text.indexOf('-');
        String head = dash >= 0 ? text.substring(0, dash) : text;
        String[] parts = head.split("\\.");
        return new int[]{part(parts, 0), part(parts, 1), part(parts, 2)};
    }

    private static int part(String[] parts, int index) {
        if (index >= parts.length) {
            return 0;
        }
        try {
            return Integer.parseInt(parts[index]);
        } catch (NumberFormatException exception) {
            return 0;
        }
    }
}
