package dev.rong.goodchat;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

final class OverheadTitles {
    private final GoodChatPlugin plugin;
    private final Map<UUID, TextDisplay> displays = new ConcurrentHashMap<>();
    private ScheduledTask task;
    private final AtomicInteger ticksUntilRefresh = new AtomicInteger();
    private volatile double offset = 0.55;

    OverheadTitles(GoodChatPlugin plugin) {
        this.plugin = plugin;
    }

    void start() {
        stop();
        double configured = plugin.getConfig().getDouble("titles.overhead.offset", 0.55);
        offset = Double.isFinite(configured) ? configured : 0.55;
        if (plugin.getConfig().getBoolean("titles.overhead.enabled", true) && plugin.settings().featureTitles()) {
            task = FoliaTasks.runGlobalTimer(plugin, this::tick, 1L, 2L);
        }
    }

    void stop() {
        FoliaTasks.cancel(task);
        task = null;
        for (TextDisplay display : displays.values()) {
            removeSafe(display);
        }
        displays.clear();
        ticksUntilRefresh.set(0);
    }

    void refreshNow() {
        ticksUntilRefresh.set(0);
        if (task != null) tick();
    }

    private void removeSafe(TextDisplay display) {
        if (display == null) return;
        try {
            if (plugin.isEnabled() && display.isValid()) {
                FoliaTasks.runEntity(plugin, display, display::remove);
            } else {
                display.remove();
            }
        } catch (Throwable ignored) {
        }
    }

    private void tick() {
        boolean refresh = ticksUntilRefresh.getAndDecrement() <= 0;
        if (refresh) ticksUntilRefresh.set(9);

        for (Map.Entry<UUID, TextDisplay> entry : displays.entrySet()) {
            Player owner = Bukkit.getPlayer(entry.getKey());
            TextDisplay display = entry.getValue();
            if (owner == null || !owner.isOnline()) {
                if (displays.remove(entry.getKey(), display)) {
                    removeSafe(display);
                }
            }
        }

        for (Player owner : Bukkit.getOnlinePlayers()) {
            FoliaTasks.runEntity(plugin, owner, () -> tickPlayer(owner, refresh));
        }
    }

    private void tickPlayer(Player owner, boolean refresh) {
        if (!owner.isOnline()) return;
        UUID id = owner.getUniqueId();
        TextDisplay display = displays.get(id);
        if (owner.isDead()) {
            if (display != null && displays.remove(id, display)) removeSafe(display);
            return;
        }
        if (display != null && (!display.isValid() || !owner.getWorld().equals(display.getWorld()))) {
            if (displays.remove(id, display)) removeSafe(display);
            display = null;
        }

        Location position = owner.getEyeLocation().add(0, offset, 0);
        position.setYaw(0);
        position.setPitch(0);

        if (refresh || display == null) {
            String raw = plugin.titles().overheadText(owner);
            if (raw.isBlank()) {
                if (display != null && displays.remove(id, display)) removeSafe(display);
                return;
            }
            Component text = Texts.style(Texts.applyPapi(owner, raw));
            if (display == null) {
                display = position.getWorld().spawn(position, TextDisplay.class, entity -> {
                    entity.setPersistent(false);
                    entity.setGravity(false);
                    entity.setVisibleByDefault(false);
                    entity.setBillboard(Display.Billboard.CENTER);
                    entity.setShadowed(true);
                    entity.setDefaultBackground(false);
                    entity.setTeleportDuration(2);
                    entity.text(text);
                });
                TextDisplay prev = displays.put(id, display);
                if (prev != null && prev != display) removeSafe(prev);
            } else if (!text.equals(display.text())) {
                TextDisplay targetDisplay = display;
                FoliaTasks.runEntity(plugin, targetDisplay, () -> targetDisplay.text(text));
            }
            TextDisplay activeDisplay = display;
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                FoliaTasks.runEntity(plugin, viewer, () -> {
                    if (!viewer.isOnline() || !activeDisplay.isValid()) return;
                    if (!viewer.equals(owner) && viewer.getWorld().equals(owner.getWorld()) && viewer.canSee(owner)) {
                        viewer.showEntity(plugin, activeDisplay);
                    } else {
                        viewer.hideEntity(plugin, activeDisplay);
                    }
                });
            }
        }
        if (display != null && display.isValid()) {
            TextDisplay activeDisplay = display;
            FoliaTasks.runEntity(plugin, activeDisplay, () -> {
                if (!activeDisplay.isValid()) return;
                if (!activeDisplay.getWorld().equals(position.getWorld())
                        || activeDisplay.getLocation().distanceSquared(position) > 0.0001) {
                    activeDisplay.teleportAsync(position);
                }
            });
        }
    }
}
