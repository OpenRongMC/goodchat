package dev.rong.goodchat.ui;

import dev.rong.goodchat.GoodChatPlugin;
import dev.rong.goodchat.Settings;
import dev.rong.goodchat.Texts;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** Player-owned titles with expiry and one-click equip controls. */
public final class TitleWarehouseMenu implements Listener {
    private final GoodChatPlugin plugin;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    public TitleWarehouseMenu(GoodChatPlugin plugin) { this.plugin = plugin; }

    public void open(Player player, int page) {
        List<String> owned = new ArrayList<>(plugin.storage().ownedTitles(player.getUniqueId()));
        owned.sort(String::compareToIgnoreCase);
        int maxPage = Math.max(0, (owned.size() - 1) / 45);
        int safe = Math.min(Math.max(0, page), maxPage);
        Holder holder = new Holder(safe);
        Inventory inventory = Bukkit.createInventory(holder, 54, Texts.style("<gold>称号仓库 <gray>" + (safe + 1) + "/" + (maxPage + 1)));
        holder.inventory = inventory;
        var timed = plugin.storage().timedTitles(player.getUniqueId());
        var equipped = plugin.titles().equipped(player);
        for (int slot = 0; slot < 45 && safe * 45 + slot < owned.size(); slot++) {
            String id = owned.get(safe * 45 + slot);
            Settings.TitleDef def = plugin.titles().resolveDef(player, id);
            if (def == null) continue;
            Long until = timed.get(id);
            String expires = until == null ? "永久" : DATE.format(Instant.ofEpochMilli(until).atZone(ZoneId.systemDefault()));
            List<net.kyori.adventure.text.Component> lore = List.of(
                    Texts.style(def.display()),
                    Texts.style("<gray>有效期: <white>" + expires),
                    Texts.style(equipped.contains(id) ? "<green>已佩戴" : "<yellow>未佩戴"),
                    Texts.style("<gray>左键佩戴 · 右键卸下"));
            inventory.setItem(slot, item(equipped.contains(id) ? Material.GOLDEN_HELMET : Material.NAME_TAG,
                    "<white>" + id, lore));
            holder.ids[slot] = id;
        }
        inventory.setItem(45, item(Material.ARROW, "<gray>返回称号管理", List.of()));
        if (safe > 0) inventory.setItem(48, item(Material.ARROW, "<yellow>上一页", List.of()));
        inventory.setItem(49, item(Material.EMERALD, "<green>称号商店", List.of()));
        if (safe < maxPage) inventory.setItem(50, item(Material.ARROW, "<yellow>下一页", List.of()));
        inventory.setItem(53, item(Material.BARRIER, "<red>关闭", List.of()));
        player.openInventory(inventory);
    }

    @EventHandler public void click(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Holder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || event.getClickedInventory() != event.getView().getTopInventory()) return;
        int slot = event.getSlot();
        if (slot == 45) { Menus.titles(player); return; }
        if (slot == 48) { open(player, holder.page - 1); return; }
        if (slot == 49) { player.closeInventory(); Bukkit.dispatchCommand(player, "titleshop"); return; }
        if (slot == 50) { open(player, holder.page + 1); return; }
        if (slot == 53) { player.closeInventory(); return; }
        if (slot < 0 || slot >= 45 || holder.ids[slot] == null) return;
        String id = holder.ids[slot];
        if (!plugin.storage().ownedTitles(player.getUniqueId()).contains(id)) { open(player, holder.page); return; }
        try {
            if (event.isRightClick()) plugin.titles().unequip(player, id);
            else plugin.titles().equip(player, id);
            plugin.refreshOverheadTitles();
            open(player, holder.page);
        } catch (IllegalStateException ex) { player.sendMessage(Texts.style("<red>" + ex.getMessage())); }
    }

    private static ItemStack item(Material material, String name, List<net.kyori.adventure.text.Component> lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Texts.style(name));
        meta.lore(lore);
        stack.setItemMeta(meta);
        return stack;
    }

    private static final class Holder implements InventoryHolder {
        private final int page;
        private final String[] ids = new String[45];
        private Inventory inventory;
        private Holder(int page) { this.page = page; }
        @Override public Inventory getInventory() { return inventory; }
    }
}
