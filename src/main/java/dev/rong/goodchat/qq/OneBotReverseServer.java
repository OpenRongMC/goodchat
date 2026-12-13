package dev.rong.goodchat.qq;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Lightweight RFC 6455 Reverse WebSocket server for OneBot v11 clients
 * (NapCatQQ, Lagrange.Core, LLOneBot). Zero external dependencies.
 */
final class OneBotReverseServer implements AutoCloseable {
    private static final String WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11";
    private static final int MAX_FRAME_BYTES = 1_048_576;

    private final String host;
    private final int port;
    private final String path;
    private final String accessToken;
    private final Runnable onClientConnected;
    private final Consumer<String> onTextMessage;
    private final Consumer<String> onDisconnected;

    private volatile boolean running;
    private ServerSocket serverSocket;
    private volatile Socket activeClient;
    private OutputStream activeOut;
    private Thread acceptThread;

    OneBotReverseServer(String host, int port, String path, String accessToken,
                        Runnable onClientConnected, Consumer<String> onTextMessage, Consumer<String> onDisconnected) {
        this.host = host == null || host.isBlank() ? "127.0.0.1" : host.trim();
        this.port = port;
        this.path = path == null || path.isBlank() ? "/onebot/v11/ws" : (path.startsWith("/") ? path : "/" + path);
        this.accessToken = accessToken == null ? "" : accessToken;
        this.onClientConnected = onClientConnected;
        this.onTextMessage = onTextMessage;
        this.onDisconnected = onDisconnected;
    }

    void start() throws IOException {
        serverSocket = new ServerSocket();
        serverSocket.setReuseAddress(true);
        serverSocket.bind(new InetSocketAddress(host, port));
        running = true;
        acceptThread = new Thread(this::acceptLoop, "goodchat-onebot-reverse-ws");
        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    boolean isClientConnected() {
        Socket s = activeClient;
        return running && s != null && !s.isClosed() && s.isConnected();
    }

    synchronized boolean sendText(String payload) {
        if (!isClientConnected() || activeOut == null) return false;
        try {
            writeFrame(activeOut, 0x1, payload.getBytes(StandardCharsets.UTF_8));
            return true;
        } catch (IOException ex) {
            closeClient("发送失败: " + ex.getMessage());
            return false;
        }
    }

    @Override
    public void close() {
        running = false;
        closeClient(null);
        ServerSocket ss = serverSocket;
        serverSocket = null;
        if (ss != null) {
            try { ss.close(); } catch (IOException ignored) { }
        }
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket client = serverSocket.accept();
                client.setTcpNoDelay(true);
                client.setSoTimeout(15_000);
                handleConnection(client);
            } catch (IOException ex) {
                if (running) {
                    onDisconnected.accept("监听异常: " + ex.getMessage());
                }
                break;
            }
        }
    }

    private void handleConnection(Socket client) {
        try {
            InputStream in = new BufferedInputStream(client.getInputStream());
            OutputStream out = client.getOutputStream();
            if (!performHandshake(in, out)) {
                client.close();
                return;
            }
            client.setSoTimeout(0);
            synchronized (this) {
                closeClient(null);
                activeClient = client;
                activeOut = out;
            }
            onClientConnected.run();
            readLoop(client, in, out);
        } catch (Exception ex) {
            closeClient("连接中断: " + ex.getMessage());
        }
    }

    private boolean performHandshake(InputStream in, OutputStream out) throws Exception {
        String requestLine = readLine(in);
        if (requestLine == null || !requestLine.startsWith("GET ")) {
            sendHttpError(out, "400 Bad Request");
            return false;
        }
        String[] parts = requestLine.split(" ");
        if (parts.length < 2) {
            sendHttpError(out, "400 Bad Request");
            return false;
        }
        String rawTarget = parts[1];
        String targetPath = rawTarget;
        String queryToken = "";
        int qIdx = rawTarget.indexOf('?');
        if (qIdx >= 0) {
            targetPath = rawTarget.substring(0, qIdx);
            for (String kv : rawTarget.substring(qIdx + 1).split("&")) {
                if (kv.startsWith("access_token=")) {
                    queryToken = kv.substring("access_token=".length());
                }
            }
        }
        if (!targetPath.equals(path) && !targetPath.equals(path + "/")) {
            sendHttpError(out, "404 Not Found");
            return false;
        }
        Map<String, String> headers = new HashMap<>();
        String line;
        while ((line = readLine(in)) != null && !line.isEmpty()) {
            int colon = line.indexOf(':');
            if (colon > 0) {
                headers.put(line.substring(0, colon).trim().toLowerCase(Locale.ROOT),
                        line.substring(colon + 1).trim());
            }
        }
        String authHeader = headers.getOrDefault("authorization", "");
        String bearer = authHeader.toLowerCase(Locale.ROOT).startsWith("bearer ")
                ? authHeader.substring(7).trim() : "";
        String candidate = !bearer.isEmpty() ? bearer : queryToken;
        if (!accessToken.isEmpty() && !MessageDigest.isEqual(
                accessToken.getBytes(StandardCharsets.UTF_8), candidate.getBytes(StandardCharsets.UTF_8))) {
            sendHttpError(out, "401 Unauthorized");
            return false;
        }
        String wsKey = headers.get("sec-websocket-key");
        if (wsKey == null || wsKey.isBlank()) {
            sendHttpError(out, "400 Bad Request");
            return false;
        }
        byte[] sha1 = MessageDigest.getInstance("SHA-1")
                .digest((wsKey.trim() + WS_GUID).getBytes(StandardCharsets.US_ASCII));
        String accept = Base64.getEncoder().encodeToString(sha1);
        String response = "HTTP/1.1 101 Switching Protocols\r\n"
                + "Upgrade: websocket\r\n"
                + "Connection: Upgrade\r\n"
                + "Sec-WebSocket-Accept: " + accept + "\r\n\r\n";
        out.write(response.getBytes(StandardCharsets.US_ASCII));
        out.flush();
        return true;
    }

    private void readLoop(Socket client, InputStream in, OutputStream out) throws IOException {
        ByteArrayOutputStream fragBuf = new ByteArrayOutputStream();
        while (running && client == activeClient && !client.isClosed()) {
            int b1 = in.read();
            if (b1 == -1) break;
            int b2 = in.read();
            if (b2 == -1) break;
            boolean fin = (b1 & 0x80) != 0;
            int opcode = b1 & 0x0F;
            boolean masked = (b2 & 0x80) != 0;
            long len = b2 & 0x7F;
            if (len == 126) {
                len = ((in.read() & 0xFF) << 8) | (in.read() & 0xFF);
            } else if (len == 127) {
                len = 0;
                for (int i = 0; i < 8; i++) len = (len << 8) | (in.read() & 0xFF);
            }
            if (len < 0 || len > MAX_FRAME_BYTES) {
                throw new IOException("WebSocket 帧超出限制");
            }
            byte[] mask = new byte[4];
            if (masked) readFully(in, mask);
            byte[] payload = new byte[(int) len];
            readFully(in, payload);
            if (masked) {
                for (int i = 0; i < payload.length; i++) payload[i] ^= mask[i & 3];
            }
            if (opcode == 0x8) { // Close
                break;
            } else if (opcode == 0x9) { // Ping -> Pong
                synchronized (this) {
                    writeFrame(out, 0xA, payload);
                }
            } else if (opcode == 0x1 || opcode == 0x0) { // Text / Continuation
                if (fragBuf.size() + payload.length > MAX_FRAME_BYTES) {
                    throw new IOException("WebSocket 聚合消息超出限制");
                }
                fragBuf.write(payload);
                if (fin) {
                    String msg = fragBuf.toString(StandardCharsets.UTF_8);
                    fragBuf.reset();
                    onTextMessage.accept(msg);
                }
            }
        }
        closeClient("客户端关闭连接");
    }

    private synchronized void closeClient(String reason) {
        Socket old = activeClient;
        activeClient = null;
        activeOut = null;
        if (old != null) {
            try { old.close(); } catch (IOException ignored) { }
            if (reason != null && running) {
                onDisconnected.accept(reason);
            }
        }
    }

    private static void writeFrame(OutputStream out, int opcode, byte[] payload) throws IOException {
        out.write(0x80 | (opcode & 0x0F));
        int len = payload.length;
        if (len <= 125) {
            out.write(len);
        } else if (len <= 65535) {
            out.write(126);
            out.write((len >> 8) & 0xFF);
            out.write(len & 0xFF);
        } else {
            out.write(127);
            for (int i = 7; i >= 0; i--) out.write((len >> (8 * i)) & 0xFF);
        }
        out.write(payload);
        out.flush();
    }

    private static void sendHttpError(OutputStream out, String status) throws IOException {
        out.write(("HTTP/1.1 " + status + "\r\nConnection: close\r\nContent-Length: 0\r\n\r\n")
                .getBytes(StandardCharsets.US_ASCII));
        out.flush();
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        int prev = -1, cur;
        while ((cur = in.read()) != -1) {
            if (cur == '\n') {
                byte[] bytes = buf.toByteArray();
                int end = prev == '\r' && bytes.length > 0 ? bytes.length - 1 : bytes.length;
                return new String(bytes, 0, end, StandardCharsets.US_ASCII);
            }
            if (buf.size() > 8192) throw new IOException("HTTP header line too long");
            buf.write(cur);
            prev = cur;
        }
        return buf.size() == 0 ? null : buf.toString(StandardCharsets.US_ASCII);
    }

    private static void readFully(InputStream in, byte[] dst) throws IOException {
        int off = 0;
        while (off < dst.length) {
            int n = in.read(dst, off, dst.length - off);
            if (n < 0) throw new EOFException("Unexpected EOF");
            off += n;
        }
    }
}
