package dev.rong.goodchat.ui;

import dev.rong.goodchat.GoodChatPlugin;
import dev.rong.goodchat.TitleShop;
import dev.rong.goodchat.Texts;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public final class TitleShopMenu implements Listener {
    private final GoodChatPlugin plugin;
    public TitleShopMenu(GoodChatPlugin plugin) { this.plugin = plugin; }

    public void open(Player player, String type, int page) {
        List<TitleShop.Listing> listings = plugin.titleShop().listings(type, player);
        int maxPage = Math.max(0, (listings.size() - 1) / 45);
        page = Math.max(0, Math.min(page, maxPage));
        Holder holder = new Holder(type, page, new String[54]);
        String heading = plugin.getConfig().getString("title-shop.ui.title", "<gold>称号商店 <gray>%type%")
                .replace("%type%", type.isBlank() ? plugin.getConfig().getString("title-shop.ui.all-types", "全部") : type);
        Inventory inventory = Bukkit.createInventory(holder, 54, Texts.style(heading));
        holder.inventory = inventory;
        for (int i = 0; i < 45 && page * 45 + i < listings.size(); i++) {
            TitleShop.Listing listing = listings.get(page * 45 + i);
            ConfigurationSection row = plugin.getConfig().getConfigurationSection("title-shop.listings." + listing.id());
            Material material = row == null ? null : Material.matchMaterial(row.getString("material", "NAME_TAG"));
            ItemStack stack = new ItemStack(material == null || !material.isItem() ? Material.NAME_TAG : material);
            ItemMeta meta = stack.getItemMeta();
            String titleName = row == null ? "<yellow>%title%" : row.getString("display", "<yellow>%title%");
            meta.displayName(Texts.style(fill(titleName, listing)));
            List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
            List<String> lines = row != null && row.contains("lore") ? row.getStringList("lore")
                    : plugin.getConfig().getStringList("title-shop.ui.default-lore");
            if (lines.isEmpty()) lines = List.of("<gray>类型: <white>%type%", "<gray>价格: <gold>%price%", "<green>点击购买");
            for (String line : lines) lore.add(Texts.style(fill(line, listing)));
            meta.lore(lore);
            stack.setItemMeta(meta);
            inventory.setItem(i, stack);
            holder.ids[i] = listing.id();
        }
        if (page > 0) inventory.setItem(45, button(Material.ARROW,
                plugin.getConfig().getString("title-shop.ui.previous", "<yellow>上一页")));
        if (page < maxPage) inventory.setItem(53, button(Material.ARROW,
                plugin.getConfig().getString("title-shop.ui.next", "<yellow>下一页")));
        inventory.setItem(49, button(Material.BARRIER,
                plugin.getConfig().getString("title-shop.ui.close", "<red>关闭")));
        player.openInventory(inventory);
    }

    private String fill(String template, TitleShop.Listing listing) {
        return template.replace("%id%", listing.id()).replace("%title%", listing.title())
                .replace("%type%", listing.type())
                .replace("%price%", plugin.titleShop().priceDescription(listing))
                .replace("%start%", date(listing.startsAt())).replace("%end%", date(listing.endsAt()));
    }

    private static String date(long timestamp) {
        return timestamp <= 0 || timestamp == Long.MAX_VALUE ? "不限"
                : DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault())
                .format(Instant.ofEpochMilli(timestamp));
    }

    private static ItemStack button(Material material, String name) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Texts.style(name));
        stack.setItemMeta(meta);
        return stack;
    }

    @EventHandler public void click(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Holder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || event.getClickedInventory() != event.getView().getTopInventory()) return;
        int slot = event.getSlot();
        if (slot == 49) { player.closeInventory(); return; }
        if (slot == 45 && holder.page > 0) { open(player, holder.type, holder.page - 1); return; }
        if (slot == 53) { open(player, holder.type, holder.page + 1); return; }
        if (slot < 0 || slot >= 45 || holder.ids[slot] == null) return;
        try { plugin.titleShop().buy(player, holder.ids[slot]); }
        catch (IllegalArgumentException | IllegalStateException ex) { player.sendMessage(Texts.style("<red>" + ex.getMessage())); }
        open(player, holder.type, holder.page);
    }

    @EventHandler public void drag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Holder) event.setCancelled(true);
    }

    private static final class Holder implements InventoryHolder {
        final String type;
        final int page;
        final String[] ids;
        Inventory inventory;
        Holder(String type, int page, String[] ids) { this.type = type; this.page = page; this.ids = ids; }
        @Override public Inventory getInventory() { return inventory; }
    }
}
