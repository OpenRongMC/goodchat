package dev.rong.goodchat.ui;

import dev.rong.goodchat.GoodChatPlugin;
import dev.rong.goodchat.Texts;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/**
 * Enhanced UI helper for GoodChat.
 * Strictly uses the isolated `rongmc_ui:ui` font when `ui.enhanced-pack: true` is enabled,
 * without touching vanilla or third-party plugin UIs.
 */
public final class UiTheme {
    private static final Key UI_FONT = Key.key("rongmc_ui", "ui");
    private static final String SHIFT_LEFT_8 = "\uF008";
    private static final String SHIFT_BACK_170 = "\uF170";
    private static final String PANEL_54 = "\uE001";
    private static final String PANEL_27 = "\uE005";
    private static final String BADGE_CHAT = "\uE010";

    private UiTheme() {
    }

    public static boolean enhancedPack() {
        GoodChatPlugin plugin = GoodChatPlugin.get();
        return plugin != null && plugin.getConfig().getBoolean("ui.enhanced-pack", false);
    }

    public static Component chestTitle(String titleMini, int size) {
        Component base = Texts.style(titleMini == null ? "<aqua>GoodChat" : titleMini);
        if (!enhancedPack()) return base;
        String glyph = size <= 27 ? PANEL_27 : PANEL_54;
        return Component.empty()
                .append(Component.text(SHIFT_LEFT_8 + glyph + SHIFT_BACK_170, NamedTextColor.WHITE).font(UI_FONT))
                .append(Component.text(BADGE_CHAT + " ", NamedTextColor.WHITE).font(UI_FONT))
                .append(base);
    }

    public static void fillToolbar(Inventory inv, int startSlot, int endSlot) {
        ItemStack pane = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        pane.editMeta(meta -> meta.displayName(Component.text(" ")));
        for (int i = startSlot; i < endSlot && i < inv.getSize(); i++) {
            if (inv.getItem(i) == null) inv.setItem(i, pane);
        }
    }
}
