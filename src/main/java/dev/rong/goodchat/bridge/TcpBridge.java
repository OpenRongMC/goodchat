package dev.rong.goodchat.bridge;

import dev.rong.goodchat.GoodChatPlugin;
import dev.rong.goodchat.Settings;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

public final class TcpBridge {
    private final GoodChatPlugin plugin;
    private volatile boolean running;
    private ServerSocket serverSocket;
    private Thread acceptThread;

    public TcpBridge(GoodChatPlugin plugin) {
        this.plugin = plugin;
    }

    public void start(Consumer<String> onMessage) {
        if (!plugin.settings().peersEnabled()) {
            return;
        }
        if (plugin.settings().peersListen()) {
            startListen(onMessage);
        }
        plugin.getLogger().info("跨服: TCP peers 已启用");
    }

    private void startListen(Consumer<String> onMessage) {
        running = true;
        acceptThread = new Thread(() -> {
            try {
                serverSocket = new ServerSocket(plugin.settings().peersPort());
                while (running) {
                    try (Socket socket = serverSocket.accept();
                         DataInputStream in = new DataInputStream(new GZIPInputStream(socket.getInputStream()))) {
                        String auth = in.readUTF();
                        if (!auth.equals("AUTH " + plugin.settings().peersKey())) {
                            continue;
                        }
                        String payload = in.readUTF();
                        onMessage.accept(payload);
                    } catch (Exception ignored) {
                    }
                }
            } catch (Exception exception) {
                if (running) {
                    plugin.getLogger().warning("TCP listen 失败: " + exception.getMessage());
                }
            }
        }, "goodchat-tcp-listen");
        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    public void publish(String payload) {
        for (Settings.Peer peer : plugin.settings().peers()) {
            try (Socket socket = new Socket(peer.host(), peer.port());
                 DataOutputStream out = new DataOutputStream(new GZIPOutputStream(socket.getOutputStream()))) {
                out.writeUTF("AUTH " + peer.key());
                out.writeUTF(payload);
                out.flush();
            } catch (Exception exception) {
                plugin.getLogger().fine("TCP push " + peer.host() + ":" + peer.port() + " 失败: " + exception.getMessage());
            }
        }
    }

    public void stop() {
        running = false;
        try {
            if (serverSocket != null) {
                serverSocket.close();
            }
        } catch (Exception ignored) {
        }
        if (acceptThread != null) {
            acceptThread.interrupt();
        }
    }
}
