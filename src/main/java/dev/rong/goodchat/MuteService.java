package dev.rong.goodchat;

import org.bukkit.entity.Player;

import java.util.Set;
import java.util.UUID;

public final class MuteService {
    private final GoodChatPlugin plugin;

    public MuteService(GoodChatPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean mute(Player viewer, UUID target) {
        if (!plugin.settings().featureMute()) {
            return false;
        }
        if (target != null && target.equals(viewer.getUniqueId())) {
            // 防误触：屏蔽自己会导致看不到自己的发言，直接拒绝（不做二次确认，避免手滑确认）
            throw new IllegalStateException("不能屏蔽自己（否则你会看不到自己的发言）");
        }
        plugin.storage().setMuted(viewer.getUniqueId(), target, true);
        return true;
    }

    public boolean unmute(Player viewer, UUID target) {
        plugin.storage().setMuted(viewer.getUniqueId(), target, false);
        return true;
    }

    public boolean isMuted(Player viewer, UUID target) {
        return plugin.storage().isMuted(viewer.getUniqueId(), target);
    }

    public Set<UUID> list(Player viewer) {
        return plugin.storage().listMuted(viewer.getUniqueId());
    }
}
