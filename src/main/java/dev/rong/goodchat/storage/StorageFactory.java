package dev.rong.goodchat.storage;

import dev.rong.goodchat.GoodChatPlugin;

public final class StorageFactory {
    private StorageFactory() {
    }

    public static Storage create(GoodChatPlugin plugin) {
        return new SqlStorage(plugin);
    }
}
