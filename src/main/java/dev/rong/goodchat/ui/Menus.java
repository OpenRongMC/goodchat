package dev.rong.goodchat.ui;

import dev.rong.goodchat.GoodChatPlugin;
import dev.rong.goodchat.UiMode;
import org.bukkit.entity.Player;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

public final class Menus {
    private static volatile boolean resolved;
    private static Method closeDialogMethod;
    private static Method dialogHome;
    private static Method dialogChannels;
    private static Method dialogTitles;
    private static Method dialogShouts;
    private static Method dialogMutes;

    private Menus() {
    }

    private static void resolveOnce() {
        if (resolved) return;
        synchronized (Menus.class) {
            if (resolved) return;
            try {
                closeDialogMethod = Player.class.getMethod("closeDialog");
            } catch (Throwable ignored) {
            }
            try {
                Class<?> cls = Class.forName("dev.rong.goodchat.ui.DialogMenus");
                dialogHome = cls.getMethod("home", Player.class);
                dialogChannels = cls.getMethod("channels", Player.class);
                dialogTitles = cls.getMethod("titles", Player.class);
                dialogShouts = cls.getMethod("shouts", Player.class);
                dialogMutes = cls.getMethod("mutes", Player.class);
            } catch (Throwable ignored) {
            }
            resolved = true;
        }
    }

    public static void clearUi(Player player) {
        if (player == null) return;
        resolveOnce();
        player.closeInventory();
        if (closeDialogMethod != null) {
            try {
                closeDialogMethod.invoke(player);
            } catch (Throwable ignored) {
            }
        }
    }

    private static boolean invokeDialog(Method method, Player player, String label) {
        resolveOnce();
        if (method == null || !UiMode.useDialog(player)) return false;
        try {
            method.invoke(null, player);
            return true;
        } catch (Throwable failure) {
            Throwable cause = failure instanceof InvocationTargetException ite && ite.getCause() != null
                    ? ite.getCause() : failure;
            GoodChatPlugin.get().getLogger().warning("Dialog " + label + " 打开失败，改用箱子: " + cause.getMessage());
            return false;
        }
    }

    public static void open(Player player) {
        clearUi(player);
        if (!invokeDialog(dialogHome, player, "home")) {
            ChestMenus.home(player);
        }
    }

    public static void channels(Player player) {
        clearUi(player);
        if (!invokeDialog(dialogChannels, player, "channels")) {
            ChestMenus.channels(player, 0);
        }
    }

    public static void titles(Player player) {
        clearUi(player);
        if (!invokeDialog(dialogTitles, player, "titles")) {
            ChestMenus.titles(player, 0);
        }
    }

    public static void shouts(Player player) {
        clearUi(player);
        if (!invokeDialog(dialogShouts, player, "shouts")) {
            ChestMenus.shouts(player);
        }
    }

    public static void mutes(Player player) {
        clearUi(player);
        if (!invokeDialog(dialogMutes, player, "mutes")) {
            ChestMenus.mutes(player);
        }
    }
}
