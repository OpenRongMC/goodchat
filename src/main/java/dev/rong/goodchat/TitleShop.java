package dev.rong.goodchat;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;

/** Per-listing Vault, item, or title-coin payment. One listing uses exactly one payment type. */
public final class TitleShop {
    private final GoodChatPlugin plugin;
    public TitleShop(GoodChatPlugin plugin) { this.plugin = plugin; }

    public record Listing(String id, String type, String title, double price, long startsAt, long endsAt,
                          boolean hideOwned, String permission) {}

    public List<Listing> listings(String type, Player viewer) {
        List<Listing> out = new ArrayList<>();
        ConfigurationSection section = plugin.getConfig().getConfigurationSection("title-shop.listings");
        if (section == null || !plugin.getConfig().getBoolean("title-shop.enabled", false)) return out;
        long now = System.currentTimeMillis();
        for (String id : section.getKeys(false)) {
            ConfigurationSection row = section.getConfigurationSection(id);
            if (row == null) continue;
            String category = row.getString("type", "default");
            String title = row.getString("title", id).toLowerCase(Locale.ROOT);
            if (type != null && !type.isBlank() && !category.equalsIgnoreCase(type)) continue;
            long start = timestamp(row.getString("starts-at", "")), end = timestamp(row.getString("ends-at", ""));
            if (start > now || end > 0 && end < now) continue;
            String permission = row.getString("permission", "");
            if (!permission.isBlank() && viewer != null && !Perms.has(viewer, permission)) continue;
            boolean hide = row.getBoolean("hide-owned", true);
            if (hide && viewer != null && plugin.storage().ownedTitles(viewer.getUniqueId()).contains(title)) continue;
            if (!plugin.settings().builtinTitles().containsKey(title) && !plugin.storage().listTitles().containsKey(title)) continue;
            out.add(new Listing(id, category, title, Math.max(0, row.getDouble("vault-price", 0)), start, end, hide, permission));
        }
        return out;
    }

    public List<String> types(Player viewer) {
        return listings("", viewer).stream().map(Listing::type).distinct().toList();
    }

    public String priceDescription(Listing listing) {
        ConfigurationSection row = plugin.getConfig().getConfigurationSection("title-shop.listings." + listing.id());
        if (row == null) return "配置错误";
        String type = row.getString("payment.type", "vault").toLowerCase(Locale.ROOT);
        if (type.equals("item")) {
            String material = row.getString("payment.item.material", "");
            int count = row.getInt("payment.item.amount", 0);
            return material + " × " + count;
        }
        if (type.equals("vault")) return listing.price() + " 金币";
        if (type.equals("title_coin")) return row.getLong("payment.title-coins", 0) + " 称号币";
        return "支付方式配置错误";
    }

    private static long timestamp(String raw) {
        if (raw == null || raw.isBlank()) return 0;
        try { return Long.parseLong(raw); } catch (NumberFormatException ignored) {}
        try { return Instant.parse(raw).toEpochMilli(); } catch (DateTimeParseException ignored) {}
        try { return LocalDateTime.parse(raw).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(); }
        catch (DateTimeParseException ex) { return Long.MAX_VALUE; }
    }

    public void buy(Player player, String id) {
        Listing listing = listings("", player).stream().filter(row -> row.id().equalsIgnoreCase(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("商品不存在、已购买或不在销售时间内"));
        if (plugin.storage().ownedTitles(player.getUniqueId()).contains(listing.title()))
            throw new IllegalStateException("你已拥有此头衔");
        ConfigurationSection row = plugin.getConfig().getConfigurationSection("title-shop.listings." + listing.id());
        if (row == null) throw new IllegalStateException("商品配置不存在");
        String payment = row.getString("payment.type", "vault").toLowerCase(Locale.ROOT);
        long coinCost = 0;
        List<ItemStack> consumedItems = null;
        if (payment.equals("vault")) {
            if (listing.price() > 0 && !plugin.economy().available()) throw new IllegalStateException("Vault 经济服务未连接");
            if (!plugin.economy().take(player, listing.price())) throw new IllegalStateException("金币不足或扣款失败");
        } else if (payment.equals("item")) {
            String name = row.getString("payment.item.material", "");
            Material material = Material.matchMaterial(name == null ? "" : name);
            int amount = row.getInt("payment.item.amount", 0);
            if (material == null || !material.isItem() || amount < 1 || amount > 2304)
                throw new IllegalStateException("物品价格配置无效");
            ItemStack itemCost = new ItemStack(material);
            if (row.contains("payment.item.custom-model-data")) {
                ItemMeta meta = itemCost.getItemMeta();
                meta.setCustomModelData(row.getInt("payment.item.custom-model-data"));
                itemCost.setItemMeta(meta);
            }
            consumedItems = takeItems(player, itemCost, amount);
            if (consumedItems == null) throw new IllegalStateException("所需物品不足");
        } else if (payment.equals("title_coin")) {
            coinCost = row.getLong("payment.title-coins", -1);
            if (coinCost < 0) throw new IllegalStateException("称号币价格配置无效");
            if (!plugin.storage().changeTitleCoins(player.getUniqueId(), -coinCost))
                throw new IllegalStateException("称号币不足");
        } else throw new IllegalStateException("未知支付方式: " + payment);
        plugin.storage().grantTitle(player.getUniqueId(), listing.title());
        if (!plugin.storage().ownedTitles(player.getUniqueId()).contains(listing.title())) {
            boolean refunded = payment.equals("item") ? refundItems(player, consumedItems)
                    : payment.equals("title_coin") ? plugin.storage().changeTitleCoins(player.getUniqueId(), coinCost)
                    : plugin.economy().refund(player, listing.price());
            if (!refunded)
                plugin.getLogger().severe("称号发放失败且退款失败: " + player.getName() + " / " + listing.id());
            throw new IllegalStateException("称号发放失败，已尝试退款；请联系管理员核对日志");
        }
        new TitleCardService(plugin).grantCountRewards(player);
        player.sendMessage(Texts.style(plugin.getConfig().getString("title-shop.purchase-message",
                "<green>你获得了头衔 <yellow>%title%").replace("%title%", listing.title())));
        plugin.getLogger().info("称号购买: " + player.getName() + " " + listing.title() + " / " + priceDescription(listing));
    }

    private static boolean matches(ItemStack stack, ItemStack price) {
        if (stack == null || stack.getType() != price.getType()) return false;
        ItemMeta expected = price.getItemMeta();
        return !expected.hasCustomModelData() || stack.hasItemMeta()
                && stack.getItemMeta().hasCustomModelData()
                && stack.getItemMeta().getCustomModelData() == expected.getCustomModelData();
    }

    private static List<ItemStack> takeItems(Player player, ItemStack price, int amount) {
        int available = 0;
        for (ItemStack stack : player.getInventory().getStorageContents())
            if (matches(stack, price)) available += stack.getAmount();
        if (available < amount) return null;
        ItemStack[] contents = player.getInventory().getStorageContents();
        List<ItemStack> consumed = new ArrayList<>();
        int left = amount;
        for (int i = 0; i < contents.length && left > 0; i++) {
            ItemStack stack = contents[i];
            if (!matches(stack, price)) continue;
            int taken = Math.min(left, stack.getAmount());
            ItemStack original = stack.clone();
            original.setAmount(taken);
            consumed.add(original);
            left -= taken;
            if (taken == stack.getAmount()) contents[i] = null;
            else stack.setAmount(stack.getAmount() - taken);
        }
        player.getInventory().setStorageContents(contents);
        return consumed;
    }

    private static boolean refundItems(Player player, List<ItemStack> items) {
        if (items == null) return false;
        var overflow = player.getInventory().addItem(items.toArray(ItemStack[]::new));
        overflow.values().forEach(stack -> player.getWorld().dropItemNaturally(player.getLocation(), stack));
        return true;
    }
}
