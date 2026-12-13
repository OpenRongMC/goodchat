package dev.rong.goodchat.qq;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.rong.goodchat.FoliaTasks;
import dev.rong.goodchat.GoodChatPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * QQ group bridge supporting:
 * - OneBot v11 Forward WebSocket (NapCatQQ / Lagrange.Core / LLOneBot)
 * - OneBot v11 Reverse WebSocket Server (ideal when bot is behind NAT)
 * - OneBot v11 HTTP API fallback for sending
 * - Official QQ Bot OpenAPI v2 Gateway (receive-only + explicit pairing code)
 * - Custom external {@link GroupBridgeAdapter} plugins (bidirectional)
 */
public final class QqBridge {
    private static final SecureRandom RANDOM = new SecureRandom();

    private final GoodChatPlugin plugin;
    private final File stateFile;
    private final QqTokenCodec tokens;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "goodchat-qq-bridge");
        thread.setDaemon(true);
        return thread;
    });

    private final Map<String, Mapping> mappings = new ConcurrentHashMap<>();
    private final Map<String, GroupBridgeAdapter> adapters = new ConcurrentHashMap<>();
    private final Set<String> verifiedTokenMappings = ConcurrentHashMap.newKeySet();
    private final Map<String, String> pairingCodes = new ConcurrentHashMap<>();
    private final Set<String> pairedMappings = ConcurrentHashMap.newKeySet();

    private volatile List<String> priority = List.of("onebot", "official");
    private volatile List<Pattern> outgoingPatterns = List.of();
    private volatile String outgoingFilterMode = "server";
    private volatile String outgoingFilterAction = "block";
    private volatile String outgoingFilterReplacement = "***";
    private volatile String onebotTransport = "forward-ws";
    private volatile String onebotHttpApiUrl = "";

    private volatile WebSocket socket;
    private volatile OneBotReverseServer reverseServer;
    private volatile ScheduledFuture<?> heartbeatTask;
    private volatile String activeMode = "off";
    private volatile boolean connected;
    private volatile boolean running;
    private volatile boolean disabled;
    private volatile String lastError = "";
    private volatile Integer sequence;
    private volatile int missedHeartbeats;

    private String key = "";
    private String appId = "";
    private String appSecret = "";
    private int modeIndex;
    private int failures;
    private int generation;
    private boolean failurePending;

    public QqBridge(GoodChatPlugin plugin) {
        this.plugin = plugin;
        this.stateFile = new File(plugin.getDataFolder(), "qq-bridge-state.yml");
        this.tokens = new QqTokenCodec(plugin.getDataFolder());
    }

    public synchronized void registerAdapter(GroupBridgeAdapter adapter) {
        String id = adapter.id().toLowerCase(Locale.ROOT);
        if (id.equals("onebot") || id.equals("official") || !id.matches("[a-z0-9_-]{2,32}"))
            throw new IllegalArgumentException("无效或保留的适配器 ID");
        adapters.put(id, adapter);
    }

    public synchronized void start() {
        if (running || !plugin.getConfig().getBoolean("qq-bridge.enabled", false)) return;
        YamlConfiguration state = YamlConfiguration.loadConfiguration(stateFile);
        disabled = state.getBoolean("disabled", false);
        if (disabled) {
            lastError = state.getString("reason", "已停用");
            return;
        }
        key = plugin.getConfig().getString("qq-bridge.connection-key", "");
        appId = plugin.getConfig().getString("qq-bridge.official.app-id", "");
        appSecret = plugin.getConfig().getString("qq-bridge.official.app-secret", "");
        if (key == null || key.length() < 16) {
            lastError = "connection-key 至少需要 16 字符";
            return;
        }
        onebotTransport = plugin.getConfig().getString("qq-bridge.onebot.transport", "forward-ws")
                .trim().toLowerCase(Locale.ROOT);
        onebotHttpApiUrl = plugin.getConfig().getString("qq-bridge.onebot.http-api-url", "").trim();
        compileOutgoingFilters();

        mappings.clear();
        verifiedTokenMappings.clear();
        pairingCodes.clear();
        pairedMappings.clear();
        for (Map<?, ?> row : plugin.getConfig().getMapList("qq-bridge.mappings")) {
            String id = value(row, "id");
            if (!id.matches("[a-z0-9_-]{1,32}")) continue;
            Mapping mapping = new Mapping(id, value(row, "channel"), value(row, "onebot-group-id"),
                    value(row, "official-group-openid"), value(row, "api-token"));
            if (plugin.channels().get(mapping.channel) != null) {
                mappings.put(id, mapping);
                if (!mapping.apiToken.isBlank() && tokens.matches(key, mapping.apiToken, mapping.fingerprint(appId))) {
                    verifiedTokenMappings.add(id);
                }
            }
        }
        if (mappings.isEmpty()) {
            lastError = "未配置有效的群与频道映射";
            return;
        }
        List<String> configured = plugin.getConfig().getStringList("qq-bridge.priority");
        priority = configured.isEmpty() ? List.of("onebot", "official") : configured.stream()
                .map(s -> s.toLowerCase(Locale.ROOT)).distinct().toList();
        running = true;
        modeIndex = 0;
        failures = 0;
        connectCurrent();
    }

    private void compileOutgoingFilters() {
        outgoingFilterMode = plugin.getConfig().getString("qq-bridge.onebot.outgoing-filter.mode", "server");
        outgoingFilterAction = plugin.getConfig().getString("qq-bridge.onebot.outgoing-filter.action", "block");
        String repl = plugin.getConfig().getString("qq-bridge.onebot.outgoing-filter.replacement", "***");
        outgoingFilterReplacement = repl == null ? "***" : repl;
        List<Pattern> compiled = new ArrayList<>();
        for (String word : plugin.getConfig().getStringList("qq-bridge.onebot.outgoing-filter.words")) {
            if (word == null || word.isBlank()) continue;
            compiled.add(Pattern.compile(Pattern.quote(word), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE));
        }
        outgoingPatterns = List.copyOf(compiled);
    }

    public synchronized void stop() {
        running = false;
        connected = false;
        generation++;
        cancelHeartbeat();
        closeTransports();
        for (GroupBridgeAdapter adapter : adapters.values()) {
            try { adapter.stop(); } catch (Exception ignored) { }
        }
        worker.shutdownNow();
        try { http.close(); } catch (Throwable ignored) { }
    }

    private synchronized void closeTransports() {
        WebSocket old = socket;
        socket = null;
        if (old != null) {
            try { old.abort(); } catch (Throwable ignored) { }
        }
        OneBotReverseServer oldRev = reverseServer;
        reverseServer = null;
        if (oldRev != null) {
            try { oldRev.close(); } catch (Throwable ignored) { }
        }
    }

    private synchronized void cancelHeartbeat() {
        ScheduledFuture<?> old = heartbeatTask;
        heartbeatTask = null;
        if (old != null) old.cancel(false);
    }

    public synchronized void reenable(String candidate) {
        String expected = key == null || key.isEmpty()
                ? plugin.getConfig().getString("qq-bridge.connection-key", "") : key;
        if (candidate == null || !constantTimeEquals(expected, candidate))
            throw new IllegalArgumentException("连接 key 错误");
        YamlConfiguration state = YamlConfiguration.loadConfiguration(stateFile);
        state.set("disabled", false);
        state.set("reason", null);
        try { state.save(stateFile); } catch (Exception ex) { throw new IllegalStateException("无法保存桥接状态", ex); }
        disabled = false;
        lastError = "";
        if (!running) start();
    }

    public String status() {
        return disabled ? "已自动停用: " + lastError : activeMode + (connected ? " 已连接" : " 未连接")
                + (lastError.isBlank() ? "" : " · " + lastError);
    }

    public List<String> statusLines() {
        List<String> lines = new ArrayList<>();
        lines.add("<gray>启用状态: " + (plugin.getConfig().getBoolean("qq-bridge.enabled", false)
                ? "<green>已启用" : "<dark_gray>未启用"));
        lines.add("<gray>当前模式: <aqua>" + activeMode
                + ("onebot".equals(activeMode) ? " <dark_gray>(" + onebotTransport + ")" : "")
                + " " + (connected ? "<green>[已连接]" : "<red>[未连接]"));
        if (disabled) lines.add("<red>自动停用原因: " + lastError);
        else if (!lastError.isBlank()) lines.add("<yellow>最近错误: " + lastError);
        lines.add("<gray>映射数量: <white>" + mappings.size()
                + " <gray>· Token 已验: <white>" + verifiedTokenMappings.size()
                + " <gray>· 官方已配对: <white>" + pairedMappings.size());
        if (!pairingCodes.isEmpty()) {
            lines.add("<gold>待配对群: <white>" + String.join(", ", pairingCodes.keySet())
                    + " <gray>(配对码见控制台)");
        }
        return lines;
    }

    public void publishChat(Player player, String channel, String message) {
        if (!running || !connected) return;
        String mode = activeMode;
        if ("official".equals(mode)) return; // Official API is receive-only by design
        String plainBody = QqMessageCodec.toPlainForQq(message);
        String outbound = outgoingText(plainBody);
        if (outbound == null || outbound.isBlank()) return;
        String senderName = QqMessageCodec.toPlainForQq(plugin.nicknames().display(player, "chat"));
        if (senderName.isBlank()) senderName = player.getName();
        String formatted = "[" + plugin.settings().serverId() + "] " + senderName + ": " + outbound;

        if ("onebot".equals(mode)) {
            for (Mapping mapping : mappings.values()) {
                if (!mapping.channel.equalsIgnoreCase(channel) || !mapping.hasOneBotGroup()) continue;
                sendOneBotGroupMessage(mapping.onebotGroup, formatted);
            }
            return;
        }
        GroupBridgeAdapter adapter = adapters.get(mode);
        if (adapter != null) {
            for (Mapping mapping : mappings.values()) {
                if (!mapping.channel.equalsIgnoreCase(channel)) continue;
                String targetGroup = mapping.hasOneBotGroup() ? mapping.onebotGroup : mapping.officialGroup;
                if (!targetGroup.isBlank()) {
                    try {
                        adapter.send(targetGroup, formatted);
                    } catch (Exception ex) {
                        plugin.getLogger().warning("QQ 适配器 " + mode + " 发送失败: " + ex.getMessage());
                    }
                }
            }
        }
    }

    private void sendOneBotGroupMessage(String groupId, String text) {
        JsonObject request = new JsonObject();
        request.addProperty("action", "send_group_msg");
        JsonObject params = new JsonObject();
        params.addProperty("group_id", Long.parseLong(groupId));
        params.addProperty("message", text);
        request.add("params", params);
        String payload = request.toString();

        OneBotReverseServer rev = reverseServer;
        if (rev != null && rev.isClientConnected()) {
            if (rev.sendText(payload)) return;
        }
        WebSocket ws = socket;
        if (ws != null && !ws.isOutputClosed()) {
            ws.sendText(payload, true).exceptionally(error -> {
                plugin.getLogger().warning("OneBot WS 发送失败: " + error.getMessage());
                if (!onebotHttpApiUrl.isBlank()) sendOneBotHttp(groupId, text);
                return null;
            });
            return;
        }
        if (!onebotHttpApiUrl.isBlank()) {
            sendOneBotHttp(groupId, text);
        }
    }

    private void sendOneBotHttp(String groupId, String text) {
        String base = onebotHttpApiUrl.endsWith("/")
                ? onebotHttpApiUrl.substring(0, onebotHttpApiUrl.length() - 1) : onebotHttpApiUrl;
        JsonObject body = new JsonObject();
        body.addProperty("group_id", Long.parseLong(groupId));
        body.addProperty("message", text);
        HttpRequest req = HttpRequest.newBuilder(URI.create(base + "/send_group_msg"))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + key)
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();
        http.sendAsync(req, HttpResponse.BodyHandlers.discarding()).exceptionally(err -> {
            plugin.getLogger().warning("OneBot HTTP 发送失败: " + err.getMessage());
            return null;
        });
    }

    String outgoingText(String message) {
        if (!"onebot".equalsIgnoreCase(outgoingFilterMode)) return message;
        String text = message;
        for (Pattern pattern : outgoingPatterns) {
            if (!pattern.matcher(text).find()) continue;
            if (!"replace".equalsIgnoreCase(outgoingFilterAction)) return null;
            text = pattern.matcher(text).replaceAll(Matcher.quoteReplacement(outgoingFilterReplacement));
        }
        return text;
    }

    private synchronized void connectCurrent() {
        if (!running || modeIndex >= priority.size()) {
            disable("所有配置模式均不可用");
            return;
        }
        String mode = priority.get(modeIndex);
        activeMode = mode;
        connected = false;
        failurePending = false;
        missedHeartbeats = 0;
        pairingCodes.clear();
        pairedMappings.clear();
        cancelHeartbeat();
        closeTransports();
        int attempt = ++generation;
        worker.execute(() -> {
            try {
                if (mode.equals("onebot")) connectOneBot(attempt);
                else if (mode.equals("official")) connectOfficial(attempt);
                else {
                    GroupBridgeAdapter adapter = adapters.get(mode);
                    if (adapter == null) throw new IllegalStateException("未知适配器 " + mode);
                    adapter.start(new AdapterContext(attempt));
                }
            } catch (Exception ex) {
                fail(attempt, ex.getMessage());
            }
        });
    }

    private List<Mapping> onebotMappings() {
        List<Mapping> out = new ArrayList<>();
        for (Mapping m : mappings.values()) {
            if (m.hasOneBotGroup()) out.add(m);
        }
        return out;
    }

    private List<Mapping> officialMappings() {
        List<Mapping> out = new ArrayList<>();
        for (Mapping m : mappings.values()) {
            if (!m.officialGroup.isBlank()) out.add(m);
        }
        return out;
    }

    private void connectOneBot(int attempt) throws Exception {
        if (onebotMappings().isEmpty()) {
            throw new IllegalArgumentException("没有配置有效的 onebot-group-id 映射");
        }
        if ("reverse-ws".equals(onebotTransport) || "reverse".equals(onebotTransport)) {
            connectOneBotReverse(attempt);
            return;
        }
        String url = plugin.getConfig().getString("qq-bridge.onebot.websocket-url", "");
        if (url == null || !(url.startsWith("ws://") || url.startsWith("wss://")))
            throw new IllegalArgumentException("OneBot WebSocket 地址无效");
        http.newWebSocketBuilder()
                .header("Authorization", "Bearer " + key)
                .connectTimeout(Duration.ofSeconds(10))
                .buildAsync(URI.create(url), new SocketListener(attempt, false))
                .whenComplete((ws, error) -> {
                    synchronized (QqBridge.this) {
                        if (error != null) fail(attempt, error.getMessage());
                        else if (attempt == generation && running) socket = ws;
                        else ws.abort();
                    }
                });
    }

    private void connectOneBotReverse(int attempt) throws Exception {
        String host = plugin.getConfig().getString("qq-bridge.onebot.reverse-ws.host", "127.0.0.1");
        int port = plugin.getConfig().getInt("qq-bridge.onebot.reverse-ws.port", 3002);
        String path = plugin.getConfig().getString("qq-bridge.onebot.reverse-ws.path", "/onebot/v11/ws");
        OneBotReverseServer server = new OneBotReverseServer(host, port, path, key,
                () -> {
                    JsonObject req = new JsonObject();
                    req.addProperty("action", "get_group_list");
                    req.addProperty("echo", "verify:membership");
                    OneBotReverseServer cur = reverseServer;
                    if (cur != null) cur.sendText(req.toString());
                    scheduleOneBotVerifyTimeout(attempt);
                },
                raw -> {
                    try {
                        handleOneBot(attempt, JsonParser.parseString(raw).getAsJsonObject());
                    } catch (Exception ex) {
                        plugin.getLogger().warning("OneBot 反向 WS 消息解析失败: " + ex.getMessage());
                    }
                },
                reason -> fail(attempt, "OneBot 反向 WS " + reason));
        synchronized (this) {
            if (attempt != generation || !running) {
                server.close();
                return;
            }
            reverseServer = server;
        }
        server.start();
        plugin.getLogger().info("OneBot 反向 WebSocket 已监听 ws://" + host + ":" + port + path
                + "（等待 NapCatQQ / Lagrange / LLOneBot 连入）");
    }

    private void scheduleOneBotVerifyTimeout(int attempt) {
        worker.schedule(() -> {
            synchronized (QqBridge.this) {
                if (running && generation == attempt && !connected) {
                    fail(attempt, "OneBot 群成员身份验证超时");
                }
            }
        }, 12, TimeUnit.SECONDS);
    }

    private void connectOfficial(int attempt) throws Exception {
        if (appId == null || appId.isBlank() || appSecret == null || appSecret.isBlank())
            throw new IllegalStateException("QQ 官方 API 凭据未配置");
        List<Mapping> targets = officialMappings();
        if (targets.isEmpty()) throw new IllegalStateException("没有配置 official-group-openid 映射");
        for (Mapping mapping : targets) {
            if (!verifiedTokenMappings.contains(mapping.id))
                throw new IllegalStateException("群 " + mapping.id + " 尚未通过 OneBot token 验证");
        }
        YamlConfiguration pairingState = YamlConfiguration.loadConfiguration(stateFile);
        for (Mapping mapping : targets) {
            String saved = pairingState.getString("paired." + mapping.id, "");
            if (saved.equals(pairingFingerprint(mapping))) pairedMappings.add(mapping.id);
        }
        JsonObject credentials = new JsonObject();
        credentials.addProperty("appId", appId);
        credentials.addProperty("clientSecret", appSecret);
        HttpRequest tokenRequest = HttpRequest.newBuilder(URI.create("https://bots.qq.com/app/getAppAccessToken"))
                .timeout(Duration.ofSeconds(15)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(credentials.toString())).build();
        HttpResponse<String> tokenResponse = http.send(tokenRequest, HttpResponse.BodyHandlers.ofString());
        if (tokenResponse.statusCode() != 200) throw new IllegalStateException("QQ token HTTP " + tokenResponse.statusCode());
        String token = value(JsonParser.parseString(tokenResponse.body()).getAsJsonObject(), "access_token");
        if (token.isBlank()) throw new IllegalStateException("QQ token 响应为空");
        String base = plugin.getConfig().getBoolean("qq-bridge.official.sandbox", false)
                ? "https://sandbox.api.sgroup.qq.com" : "https://api.sgroup.qq.com";
        HttpRequest gatewayRequest = HttpRequest.newBuilder(URI.create(base + "/gateway/bot"))
                .timeout(Duration.ofSeconds(15)).header("Authorization", "QQBot " + token).GET().build();
        HttpResponse<String> gatewayResponse = http.send(gatewayRequest, HttpResponse.BodyHandlers.ofString());
        if (gatewayResponse.statusCode() != 200) throw new IllegalStateException("QQ gateway HTTP " + gatewayResponse.statusCode());
        String url = value(JsonParser.parseString(gatewayResponse.body()).getAsJsonObject(), "url");
        if (!url.startsWith("wss://")) throw new IllegalStateException("QQ gateway 地址无效");
        http.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(10))
                .buildAsync(URI.create(url), new SocketListener(attempt, true, token))
                .whenComplete((ws, error) -> {
                    synchronized (QqBridge.this) {
                        if (error != null) fail(attempt, error.getMessage());
                        else if (attempt == generation && running) socket = ws;
                        else ws.abort();
                    }
                });
    }

    private final class SocketListener implements WebSocket.Listener {
        private final int attempt;
        private final boolean official;
        private final String officialToken;
        private final StringBuilder text = new StringBuilder();

        SocketListener(int attempt, boolean official) {
            this(attempt, official, "");
        }

        SocketListener(int attempt, boolean official, String officialToken) {
            this.attempt = attempt;
            this.official = official;
            this.officialToken = officialToken;
        }

        @Override
        public void onOpen(WebSocket ws) {
            synchronized (QqBridge.this) {
                if (!running || attempt != generation) {
                    ws.abort();
                    return;
                }
                socket = ws;
            }
            ws.request(1);
            if (!official) {
                JsonObject request = new JsonObject();
                request.addProperty("action", "get_group_list");
                request.addProperty("echo", "verify:membership");
                ws.sendText(request.toString(), true);
                scheduleOneBotVerifyTimeout(attempt);
            }
        }

        @Override
        public CompletionStage<?> onText(WebSocket ws, CharSequence part, boolean last) {
            if (text.length() + part.length() > 1_048_576) {
                fail(attempt, "QQ 消息帧超出 1 MiB 限制");
                return null;
            }
            text.append(part);
            if (last) {
                String raw = text.toString();
                text.setLength(0);
                try {
                    JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
                    if (official) handleOfficial(ws, attempt, officialToken, obj);
                    else handleOneBot(attempt, obj);
                } catch (Exception ex) {
                    plugin.getLogger().warning("QQ群消息解析失败: " + ex.getMessage());
                }
            }
            ws.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket ws, int code, String reason) {
            fail(attempt, "连接关闭 " + code + " " + reason);
            return null;
        }

        @Override
        public void onError(WebSocket ws, Throwable error) {
            fail(attempt, error.getMessage());
        }
    }

    private synchronized void handleOneBot(int attempt, JsonObject event) {
        if (attempt != generation) return;
        String echo = value(event, "echo");
        if (echo.equals("verify:membership")) {
            if (!"ok".equalsIgnoreCase(value(event, "status"))
                    || !"0".equals(value(event, "retcode"))) {
                fail(attempt, "OneBot 无法读取已加入的群列表");
                return;
            }
            JsonElement data = event.get("data");
            if (data == null || !data.isJsonArray()) {
                fail(attempt, "OneBot 群列表响应格式无效");
                return;
            }
            Set<String> joined = new HashSet<>();
            for (JsonElement row : data.getAsJsonArray()) {
                if (row.isJsonObject()) joined.add(value(row.getAsJsonObject(), "group_id"));
            }
            List<Mapping> targets = onebotMappings();
            for (Mapping mapping : targets) {
                if (!joined.contains(mapping.onebotGroup)) {
                    fail(attempt, "OneBot 账号尚未加入群 " + mapping.id);
                    return;
                }
            }
            for (Mapping verified : targets) {
                try {
                    String token = tokens.seal(key, verified.fingerprint(appId));
                    verifiedTokenMappings.add(verified.id);
                    Bukkit.getConsoleSender().sendMessage(Component.text("[GoodChat] 群 " + verified.id
                            + " OneBot 验证通过。API 模式 token: " + token, NamedTextColor.GOLD));
                } catch (Exception ex) {
                    fail(attempt, "签发群 token 失败: " + ex.getMessage());
                    return;
                }
            }
            connected(attempt);
            return;
        }
        if (echo.startsWith("verify:")) return;
        if (!connected || !"message".equals(value(event, "post_type"))
                || !"group".equals(value(event, "message_type"))) return;
        String group = value(event, "group_id");
        String parsed = QqMessageCodec.fromOneBotEvent(event);
        if (parsed.isBlank()) return;
        for (Mapping mapping : mappings.values()) {
            if (mapping.onebotGroup.equals(group)) {
                JsonObject sender = object(event, "sender");
                String name = value(sender, "card");
                if (name.isBlank()) name = value(sender, "nickname");
                deliver(mapping, name, parsed);
            }
        }
    }

    private synchronized void handleOfficial(WebSocket ws, int attempt, String token, JsonObject event) {
        if (attempt != generation) return;
        int op = event.has("op") ? event.get("op").getAsInt() : -1;
        if (op == 10) {
            JsonObject hello = object(event, "d");
            long interval = hello.has("heartbeat_interval") ? hello.get("heartbeat_interval").getAsLong() : 45000;
            JsonObject identity = new JsonObject();
            identity.addProperty("op", 2);
            JsonObject d = new JsonObject();
            d.addProperty("token", "QQBot " + token);
            d.addProperty("intents", 1 << 25);
            JsonArray shard = new JsonArray();
            shard.add(0);
            shard.add(1);
            d.add("shard", shard);
            JsonObject properties = new JsonObject();
            properties.addProperty("$os", "linux");
            properties.addProperty("$browser", "GoodChat");
            properties.addProperty("$device", "GoodChat");
            d.add("properties", properties);
            identity.add("d", d);
            ws.sendText(identity.toString(), true);
            cancelHeartbeat();
            missedHeartbeats = 0;
            heartbeatTask = worker.scheduleAtFixedRate(() -> {
                if (!running || attempt != generation || ws.isOutputClosed()) return;
                if (++missedHeartbeats > 2) {
                    fail(attempt, "QQ 官方网关心跳超时");
                    return;
                }
                ws.sendText("{\"op\":1,\"d\":" + (sequence == null ? "null" : sequence) + "}", true);
            }, Math.max(1000, interval), Math.max(1000, interval), TimeUnit.MILLISECONDS);
            return;
        }
        if (op == 11) { // Heartbeat ACK
            missedHeartbeats = 0;
            return;
        }
        if (op == 7) { // Reconnect requested by Tencent gateway
            fail(attempt, "QQ 官方网关要求重连");
            return;
        }
        if (op == 9) {
            fail(attempt, "QQ 官方 API 拒绝会话或群消息权限");
            return;
        }
        if (op != 0) return;
        if (event.has("s") && !event.get("s").isJsonNull()) sequence = event.get("s").getAsInt();
        String type = value(event, "t");
        if (type.equals("READY")) {
            for (Mapping mapping : officialMappings()) {
                if (!pairedMappings.contains(mapping.id)) {
                    String code = String.format("%08d", RANDOM.nextInt(100_000_000));
                    pairingCodes.put(mapping.id, code);
                    Bukkit.getConsoleSender().sendMessage(Component.text("[GoodChat] 请管理员在 QQ 群 "
                            + mapping.id + " 内 @官方机器人发送配对码 " + code
                            + "；配对前不会转发该群消息。", NamedTextColor.GOLD));
                }
            }
            if (pairingCodes.isEmpty()) connected(attempt);
            else worker.schedule(() -> {
                synchronized (QqBridge.this) {
                    if (running && generation == attempt && !pairingCodes.isEmpty()) fail(attempt, "官方群配对超时");
                }
            }, Math.max(30, plugin.getConfig().getInt("qq-bridge.official.pairing-timeout-seconds", 300)), TimeUnit.SECONDS);
            return;
        }
        if (!type.equals("GROUP_AT_MESSAGE_CREATE") && !type.equals("GROUP_MESSAGE_CREATE")) return;
        JsonObject data = object(event, "d");
        String group = value(data, "group_openid");
        for (Mapping mapping : mappings.values()) {
            if (mapping.officialGroup.equals(group) && verifiedTokenMappings.contains(mapping.id)) {
                if (!pairedMappings.contains(mapping.id)) {
                    String code = pairingCodes.get(mapping.id);
                    String content = value(data, "content");
                    if (type.equals("GROUP_AT_MESSAGE_CREATE") && code != null
                            && Pattern.compile("(?<![0-9])" + Pattern.quote(code) + "(?![0-9])")
                            .matcher(content).find()) {
                        pairedMappings.add(mapping.id);
                        pairingCodes.remove(mapping.id);
                        YamlConfiguration state = YamlConfiguration.loadConfiguration(stateFile);
                        state.set("paired." + mapping.id, pairingFingerprint(mapping));
                        try {
                            state.save(stateFile);
                        } catch (Exception ex) {
                            fail(attempt, "保存 QQ 群配对状态失败");
                            return;
                        }
                        plugin.getLogger().info("QQ 官方群 " + mapping.id + " 已完成显式配对");
                        if (pairingCodes.isEmpty()) connected(attempt);
                    }
                    return;
                }
                JsonObject author = object(data, "author");
                String name = value(author, "username");
                if (name.isBlank()) name = value(author, "member_openid");
                deliver(mapping, name, value(data, "content"));
            }
        }
    }

    private void deliver(Mapping mapping, String name, String message) {
        if (message == null || message.isBlank()) return;
        String safeName = name == null || name.isBlank() ? "群成员" : name.replaceAll("[\\r\\n]", " ");
        String safeMessage = message.replaceAll("[\\r\\n]", " ");
        if (safeMessage.length() > 500) safeMessage = safeMessage.substring(0, 500) + "…";
        String finalMessage = safeMessage;
        FoliaTasks.runGlobal(plugin, () -> {
            Component component = Component.text("[QQ][" + mapping.channel + "] ", NamedTextColor.AQUA)
                    .append(Component.text(safeName + ": " + finalMessage, NamedTextColor.WHITE));
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                if (plugin.channels().canHear(viewer, mapping.channel, null)) viewer.sendMessage(component);
            }
            Bukkit.getConsoleSender().sendMessage(component);
            if (plugin.settings().historyEnabled())
                plugin.storage().addHistory(mapping.channel, "QQ:" + safeName, "", finalMessage, System.currentTimeMillis());
        });
    }

    private synchronized void connected(int attempt) {
        if (!running || generation != attempt) return;
        connected = true;
        failures = 0;
        lastError = "";
        plugin.getLogger().info("群服互联已连接: " + activeMode);
    }

    private synchronized void fail(int attempt, String reason) {
        if (!running || generation != attempt || failurePending) return;
        failurePending = true;
        connected = false;
        pairingCodes.clear();
        cancelHeartbeat();
        lastError = reason == null ? "未知错误" : reason;
        closeTransports();
        int max = Math.max(1, plugin.getConfig().getInt("qq-bridge.max-retries", 3));
        failures++;
        plugin.getLogger().warning("群服互联 " + activeMode + " 失败 " + failures + "/" + max + ": " + lastError);
        if (failures >= max) {
            failures = 0;
            if (plugin.getConfig().getBoolean("qq-bridge.fallback", true)) modeIndex++;
            else modeIndex = priority.size();
        }
        if (modeIndex >= priority.size()) {
            disable("重试达到上限：" + lastError);
            return;
        }
        int delay = Math.max(1, plugin.getConfig().getInt("qq-bridge.retry-seconds", 10));
        worker.schedule(this::connectCurrent, delay, TimeUnit.SECONDS);
    }

    private synchronized void disable(String reason) {
        running = false;
        disabled = true;
        connected = false;
        activeMode = "off";
        lastError = reason;
        cancelHeartbeat();
        closeTransports();
        YamlConfiguration state = YamlConfiguration.loadConfiguration(stateFile);
        state.set("disabled", true);
        state.set("reason", reason);
        try {
            state.save(stateFile);
        } catch (Exception ex) {
            plugin.getLogger().warning("保存 QQ 停用状态失败: " + ex.getMessage());
        }
        plugin.getLogger().severe("群服互联已自动停用：" + reason);
    }

    private static boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    private String pairingFingerprint(Mapping mapping) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(
                    (mapping.fingerprint(appId) + "\n" + mapping.apiToken).getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            throw new IllegalStateException("QQ 配对指纹失败", ex);
        }
    }

    private static String value(Map<?, ?> map, String key) {
        Object x = map.get(key);
        return x == null ? "" : String.valueOf(x).trim();
    }

    private static String value(JsonObject object, String key) {
        JsonElement x = object.get(key);
        return x == null || x.isJsonNull() ? "" : x.getAsString();
    }

    private static JsonObject object(JsonObject object, String key) {
        JsonElement x = object.get(key);
        return x != null && x.isJsonObject() ? x.getAsJsonObject() : new JsonObject();
    }

    private record Mapping(String id, String channel, String onebotGroup, String officialGroup, String apiToken) {
        boolean hasOneBotGroup() {
            return onebotGroup != null && onebotGroup.matches("[0-9]{5,20}");
        }

        String fingerprint(String appId) {
            return id + "\n" + channel + "\n" + onebotGroup + "\n" + officialGroup + "\n" + appId;
        }
    }

    private final class AdapterContext implements GroupBridgeAdapter.Context {
        private final int attempt;

        AdapterContext(int attempt) {
            this.attempt = attempt;
        }

        @Override
        public void connected() {
            QqBridge.this.connected(attempt);
        }

        @Override
        public void failed(String reason) {
            QqBridge.this.fail(attempt, reason);
        }

        @Override
        public void incoming(String mappingId, String sender, String message) {
            Mapping mapping = mappings.get(mappingId);
            if (mapping != null && verifiedTokenMappings.contains(mapping.id))
                deliver(mapping, sender, message);
        }
    }
}
