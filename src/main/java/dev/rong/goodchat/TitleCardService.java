package dev.rong.goodchat;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import net.kyori.adventure.title.Title;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/** Signed by the plugin namespace through PDC; cards grant permanent or timed ownership. */
public final class TitleCardService implements Listener {
    private final GoodChatPlugin plugin;
    private final NamespacedKey titleKey;
    private final NamespacedKey daysKey;

    public TitleCardService(GoodChatPlugin plugin) {
        this.plugin = plugin;
        titleKey = new NamespacedKey(plugin, "title_card_id");
        daysKey = new NamespacedKey(plugin, "title_card_days");
    }

    public ItemStack create(String title, int days) {
        String id = title.toLowerCase(Locale.ROOT);
        if (!plugin.settings().builtinTitles().containsKey(id) && !plugin.storage().listTitles().containsKey(id))
            throw new IllegalArgumentException("头衔不存在: " + id);
        if (days < 0 || days > 36500) throw new IllegalArgumentException("天数须在 0 至 36500 之间，0 为永久");
        Material configured = Material.matchMaterial(plugin.getConfig().getString("title-cards.item.material", "PAPER"));
        ItemStack card = new ItemStack(configured == null || !configured.isItem() ? Material.PAPER : configured);
        ItemMeta meta = card.getItemMeta();
        String duration = days == 0 ? plugin.getConfig().getString("title-cards.item.permanent", "永久") : days + " 天";
        meta.displayName(Texts.style(cardText(plugin.getConfig().getString("title-cards.item.name", "<gold>头衔卡 <white>%title%"), id, days, duration)));
        List<String> configuredLore = plugin.getConfig().getStringList("title-cards.item.lore");
        if (configuredLore.isEmpty()) configuredLore = List.of("<gray>有效期: %duration%", "<yellow>右键使用");
        List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
        for (String line : configuredLore) lore.add(Texts.style(cardText(line, id, days, duration)));
        meta.lore(lore);
        meta.getPersistentDataContainer().set(titleKey, PersistentDataType.STRING, id);
        meta.getPersistentDataContainer().set(daysKey, PersistentDataType.INTEGER, days);
        card.setItemMeta(meta);
        return card;
    }

    private static String cardText(String input, String id, int days, String duration) {
        return input.replace("%title%", id).replace("%days%", Integer.toString(days))
                .replace("%duration%", duration);
    }

    public ItemStack random(String category, int days) {
        List<String> ids = plugin.getConfig().getStringList("title-cards.random." + category);
        List<String> valid = new ArrayList<>();
        for (String id : ids) {
            String key = id.toLowerCase(Locale.ROOT);
            if (plugin.settings().builtinTitles().containsKey(key) || plugin.storage().listTitles().containsKey(key)) valid.add(key);
        }
        if (valid.isEmpty()) throw new IllegalArgumentException("随机卡类型为空或头衔不存在: " + category);
        return create(valid.get(ThreadLocalRandom.current().nextInt(valid.size())), days);
    }

    @EventHandler
    public void onUse(PlayerInteractEvent event) {
        if (!event.getAction().isRightClick() || event.getHand() != EquipmentSlot.HAND) return;
        ItemStack item = event.getItem();
        if (item == null || !item.hasItemMeta()) return;
        ItemMeta meta = item.getItemMeta();
        String id = meta.getPersistentDataContainer().get(titleKey, PersistentDataType.STRING);
        if (id == null) return;
        event.setCancelled(true);
        int days = meta.getPersistentDataContainer().getOrDefault(daysKey, PersistentDataType.INTEGER, 0);
        Player player = event.getPlayer();
        if (!plugin.settings().builtinTitles().containsKey(id) && !plugin.storage().listTitles().containsKey(id)) {
            player.sendMessage(Texts.style("<red>该头衔已删除，卡片未消耗")); return;
        }
        if (plugin.storage().ownedTitles(player.getUniqueId()).contains(id)) {
            player.sendMessage(Texts.style("<yellow>你已拥有此头衔，卡片未消耗")); return;
        }
        long expires = days == 0 ? 0 : System.currentTimeMillis() + days * 86_400_000L;
        plugin.storage().grantTimedTitle(player.getUniqueId(), id, expires);
        if (!plugin.storage().ownedTitles(player.getUniqueId()).contains(id)) {
            player.sendMessage(Texts.style("<red>存储失败，卡片未消耗")); return;
        }
        item.setAmount(item.getAmount() - 1);
        announce(player, id);
        grantCountRewards(player);
    }

    private void announce(Player player, String id) {
        String message = plugin.getConfig().getString("title-cards.acquire-message.text", "<green>已获得头衔 <yellow>%title%")
                .replace("%title%", id);
        String type = plugin.getConfig().getString("title-cards.acquire-message.type", "msg").toLowerCase(Locale.ROOT);
        switch (type) {
            case "bar", "actionbar" -> player.sendActionBar(Texts.style(message));
            case "title" -> player.showTitle(Title.title(Texts.style(message), Texts.style("")));
            default -> player.sendMessage(Texts.style(message));
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) { grantCountRewards(event.getPlayer()); }

    public void grantCountRewards(Player player) {
        if (!plugin.getConfig().getBoolean("title-count-rewards.enabled", false)) return;
        int count = plugin.storage().ownedTitles(player.getUniqueId()).size();
        ConfigurationSection rewards = plugin.getConfig().getConfigurationSection("title-count-rewards.rewards");
        if (rewards == null) return;
        for (Map.Entry<String, Object> ignored : rewards.getValues(false).entrySet()) {
            ConfigurationSection row = rewards.getConfigurationSection(ignored.getKey());
            if (row == null || count < row.getInt("count", Integer.MAX_VALUE)) continue;
            String id = row.getString("title", "").toLowerCase(Locale.ROOT);
            if (id.isBlank() || plugin.storage().ownedTitles(player.getUniqueId()).contains(id)) continue;
            try {
                plugin.titles().grant(player.getUniqueId(), id, false);
                player.sendMessage(Texts.style("<green>称号数量奖励: <yellow>" + id));
            } catch (IllegalArgumentException | IllegalStateException ex) {
                plugin.getLogger().warning("称号数量奖励配置无效: " + id + " (" + ex.getMessage() + ")");
            }
        }
    }
}
