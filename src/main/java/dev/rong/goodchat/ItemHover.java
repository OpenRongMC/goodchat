package dev.rong.goodchat;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;

import java.util.Map;

public final class ItemHover {
    private final GoodChatPlugin plugin;

    public ItemHover(GoodChatPlugin plugin) {
        this.plugin = plugin;
    }

    /** 将消息中的 token 换成带物品 hover 的 MiniMessage 片段（用 display 名）；完整 Component 在 FormatEngine 拼。 */
    public String replaceToken(Player player, String message) {
        if (!plugin.settings().itemShowEnabled() || !Perms.has(player, "goodchat.item")) {
            return message;
        }
        String token = plugin.settings().itemToken();
        if (token == null || token.isBlank() || !message.contains(token)) {
            return message;
        }
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand == null || hand.getType().isAir()) {
            return message.replace(token, "");
        }
        String name = itemName(hand);
        String piece = Texts.applyVars(plugin.settings().itemFormat(), Map.of("item", name));
        return message.replace(token, piece);
    }

    public Component itemComponent(Player player) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand == null || hand.getType().isAir()) {
            return Component.empty();
        }
        String name = itemName(hand);
        String piece = Texts.applyVars(plugin.settings().itemFormat(), Map.of("item", name));
        Component base = Texts.style(piece);
        try {
            return base.hoverEvent(hand.asHoverEvent());
        } catch (Throwable ignored) {
            return base.hoverEvent(HoverEvent.showText(Component.text(name)));
        }
    }

    public Component showComponent(Player player, String selector) {
        String key = selector.trim().toLowerCase(java.util.Locale.ROOT);
        ItemStack stack;
        if (key.equals("hand") || key.equals("mainhand")) stack = player.getInventory().getItemInMainHand();
        else if (key.equals("offhand")) stack = player.getInventory().getItemInOffHand();
        else if (key.matches("#[1-9]")) stack = player.getInventory().getItem(Integer.parseInt(key.substring(1)) - 1);
        else {
            NamespacedKey id = NamespacedKey.fromString(key);
            Material material = id == null ? null : org.bukkit.Registry.MATERIAL.get(id);
            stack = material == null || material.isAir() ? null : new ItemStack(material);
        }
        if (stack == null || stack.getType().isAir()) return Component.text("[未知物品: " + selector + "]");
        Component name = displayName(stack);
        String format = plugin.settings().itemFormat();
        int slot = format.indexOf("%item%");
        Component base = slot < 0 ? Texts.style(format) : Texts.style(format.substring(0, slot))
                .append(name).append(Texts.style(format.substring(slot + 6)));
        try { return base.hoverEvent(stack.asHoverEvent()); }
        catch (Throwable ignored) { return base.hoverEvent(HoverEvent.showText(name)); }
    }

    private static Component displayName(ItemStack stack) {
        ItemMeta meta = stack.getItemMeta();
        if (meta != null && meta.hasDisplayName()) return meta.displayName();
        return Component.translatable(stack.getType().translationKey());
    }

    private static String itemName(ItemStack stack) {
        ItemMeta meta = stack.getItemMeta();
        if (meta != null && meta.hasDisplayName()) {
            return PlainTextComponentSerializer.plainText().serialize(meta.displayName());
        }
        return stack.getType().name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
    }
}
