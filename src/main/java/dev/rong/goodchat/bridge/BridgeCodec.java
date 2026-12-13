package dev.rong.goodchat.bridge;

import com.google.gson.Gson;

public final class BridgeCodec {
    private static final Gson GSON = new Gson();

    private BridgeCodec() {
    }

    public static String encode(BridgeEvent event) {
        return GSON.toJson(event);
    }

    public static BridgeEvent decode(String json) {
        return GSON.fromJson(json, BridgeEvent.class);
    }
}
