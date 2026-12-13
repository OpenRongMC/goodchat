package dev.rong.goodchat.bridge;

import dev.rong.goodchat.GoodChatPlugin;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPubSub;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

public final class RedisBridge {
    private final GoodChatPlugin plugin;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private Thread thread;
    private volatile JedisPubSub sub;

    public RedisBridge(GoodChatPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean start(Consumer<String> onMessage) {
        if (!plugin.settings().redisEnabled()) {
            return false;
        }
        try (Jedis test = connect()) {
            test.ping();
        } catch (Exception exception) {
            plugin.getLogger().warning("Redis 连接失败: " + exception.getMessage());
            return false;
        }
        running.set(true);
        thread = new Thread(() -> {
            int backoffMs = 2000;
            while (running.get()) {
                try (Jedis jedis = connect()) {
                    sub = new JedisPubSub() {
                        @Override
                        public void onMessage(String channel, String message) {
                            onMessage.accept(message);
                        }
                    };
                    backoffMs = 2000;
                    plugin.getLogger().info("跨服: Redis 已订阅 " + plugin.settings().redisChannel());
                    jedis.subscribe(sub, plugin.settings().redisChannel());
                } catch (Exception exception) {
                    if (!running.get()) {
                        break;
                    }
                    plugin.getLogger().warning("Redis 订阅断开，" + (backoffMs / 1000) + "s 后重连: "
                            + exception.getMessage());
                    try {
                        Thread.sleep(backoffMs);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                    backoffMs = Math.min(30000, backoffMs * 2);
                }
            }
        }, "goodchat-redis");
        thread.setDaemon(true);
        thread.start();
        plugin.getLogger().info("跨服: Redis Pub/Sub 已启用 (" + plugin.settings().redisChannel() + ")");
        return true;
    }

    public void publish(String payload) {
        try (Jedis jedis = connect()) {
            jedis.publish(plugin.settings().redisChannel(), payload);
        } catch (Exception exception) {
            plugin.getLogger().warning("Redis 发布失败: " + exception.getMessage());
        }
    }

    public void stop() {
        running.set(false);
        try {
            if (sub != null) {
                sub.unsubscribe();
            }
        } catch (Exception ignored) {
        }
        if (thread != null) {
            thread.interrupt();
            try {
                thread.join(3000);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private Jedis connect() {
        Jedis jedis = new Jedis(plugin.settings().redisHost(), plugin.settings().redisPort());
        String password = plugin.settings().redisPassword();
        if (password != null && !password.isBlank()) {
            jedis.auth(password);
        }
        return jedis;
    }
}
