package dev.rong.goodchat.storage;

import dev.rong.goodchat.GoodChatPlugin;
import dev.rong.goodchat.Settings;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class SqlStorage implements Storage {
    private final GoodChatPlugin plugin;
    private Connection connection;
    private final boolean mysql;

    public SqlStorage(GoodChatPlugin plugin) {
        this.plugin = plugin;
        this.mysql = !plugin.settings().sqlite();
    }

    private String t(String name) {
        return plugin.settings().tablePrefix() + name;
    }

    @Override
    public void open() throws Exception {
        Settings s = plugin.settings();
        if (mysql) {
            Class.forName("com.mysql.cj.jdbc.Driver");
            connection = DriverManager.getConnection(
                    "jdbc:mysql://" + s.mysqlHost() + ":" + s.mysqlPort() + "/" + s.mysqlDatabase()
                            + "?useSSL=false&allowPublicKeyRetrieval=true&characterEncoding=utf8",
                    s.mysqlUser(), s.mysqlPassword() == null ? "" : s.mysqlPassword());
        } else {
            Class.forName("org.sqlite.JDBC");
            File file = new File(plugin.getDataFolder(), s.sqliteFile());
            File parent = file.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            // 某些主机禁止写系统临时目录，sqlite-jdbc 解压原生库会失败；改用插件数据目录。
            File tmp = new File(plugin.getDataFolder(), "tmp");
            if (!tmp.exists()) {
                tmp.mkdirs();
            }
            if (tmp.isDirectory() && tmp.canWrite()) {
                System.setProperty("org.sqlite.tmpdir", tmp.getAbsolutePath());
            }
            connection = DriverManager.getConnection("jdbc:sqlite:" + file.getAbsolutePath());
        }
        try (Statement st = connection.createStatement()) {
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + t("player_prefs") + " ("
                    + "uuid VARCHAR(36) PRIMARY KEY,"
                    + "active_channel VARCHAR(64),"
                    + "listening TEXT,"
                    + "equipped_title VARCHAR(64),"
                    + "complex_mode INT,"
                    + "ui_chest INT)");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + t("mutes") + " ("
                    + "viewer VARCHAR(36), target VARCHAR(36), PRIMARY KEY(viewer,target))");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + t("friends") + " ("
                    + "owner VARCHAR(36), target VARCHAR(36), status VARCHAR(16), PRIMARY KEY(owner,target))");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + t("mail") + " ("
                    + (mysql ? "id BIGINT PRIMARY KEY AUTO_INCREMENT" : "id INTEGER PRIMARY KEY AUTOINCREMENT")
                    + ", target VARCHAR(36), sender VARCHAR(64), body TEXT, time_ms BIGINT, is_read INT)");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + t("titles") + " ("
                    + "id VARCHAR(64) PRIMARY KEY, display TEXT, hover TEXT, permission VARCHAR(128))");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + t("player_titles") + " ("
                    + "uuid VARCHAR(36), title_id VARCHAR(64), PRIMARY KEY(uuid,title_id))");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + t("timed_titles") + " ("
                    + "uuid VARCHAR(36), title_id VARCHAR(64), expires_at BIGINT, PRIMARY KEY(uuid,title_id))");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + t("title_coins") + " ("
                    + "uuid VARCHAR(36) PRIMARY KEY, balance BIGINT NOT NULL DEFAULT 0)");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + t("filter_words") + " ("
                    + "word VARCHAR(128) PRIMARY KEY)");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + t("shout_cooldown") + " ("
                    + "uuid VARCHAR(36), mega_id VARCHAR(64), until_ms BIGINT, PRIMARY KEY(uuid,mega_id))");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + t("channels") + " ("
                    + "id VARCHAR(64) PRIMARY KEY, display TEXT, permission VARCHAR(128),"
                    + "listen_default INT, cross_server INT, is_private INT, password VARCHAR(128), owner_uuid VARCHAR(36))");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + t("history") + " ("
                    + "id INTEGER PRIMARY KEY " + (mysql ? "AUTO_INCREMENT" : "AUTOINCREMENT") + ","
                    + "channel VARCHAR(64), sender VARCHAR(64), uuid VARCHAR(36), message TEXT, time_ms BIGINT)");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + t("reports") + " ("
                    + "id INTEGER PRIMARY KEY " + (mysql ? "AUTO_INCREMENT" : "AUTOINCREMENT") + ","
                    + "time_ms BIGINT, server VARCHAR(64), reporter VARCHAR(64), reporter_uuid VARCHAR(36),"
                    + "target VARCHAR(64), target_uuid VARCHAR(36), reason TEXT)");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + t("nicknames") + " (uuid VARCHAR(36) PRIMARY KEY, nick TEXT)");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + t("chat_counts") + " (uuid VARCHAR(36) PRIMARY KEY, cnt INT)");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + t("chat_bans") + " (uuid VARCHAR(36) PRIMARY KEY)");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + t("channel_bans") + " (uuid VARCHAR(36), channel VARCHAR(64), PRIMARY KEY(uuid,channel))");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + t("channel_access") + " (uuid VARCHAR(36), channel VARCHAR(64), PRIMARY KEY(uuid,channel))");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + t("channel_staff") + " ("
                    + "channel VARCHAR(64), uuid VARCHAR(36), role VARCHAR(16), PRIMARY KEY(channel,uuid))");
            try { st.executeUpdate("ALTER TABLE " + t("channels") + " ADD COLUMN is_private INT DEFAULT 0"); } catch (Exception ignored) {}
            try { st.executeUpdate("ALTER TABLE " + t("channels") + " ADD COLUMN password VARCHAR(128) DEFAULT ''"); } catch (Exception ignored) {}
            try { st.executeUpdate("ALTER TABLE " + t("channels") + " ADD COLUMN owner_uuid VARCHAR(36) DEFAULT ''"); } catch (Exception ignored) {}
            try { st.executeUpdate("ALTER TABLE " + t("player_prefs") + " ADD COLUMN speaking TEXT"); } catch (Exception ignored) {}
        }
    }

    @Override
    public void close() {
        try {
            if (connection != null) {
                connection.close();
            }
        } catch (Exception ignored) {
        }
    }

    private synchronized Connection c() throws Exception {
        if (connection == null || connection.isClosed() || (mysql && !connection.isValid(2))) {
            try {
                if (connection != null) connection.close();
            } catch (Exception ignored) {
            }
            connection = null;
            open();
        }
        return connection;
    }

    @Override
    public String getActiveChannel(UUID player) {
        try (PreparedStatement ps = c().prepareStatement(
                "SELECT active_channel FROM " + t("player_prefs") + " WHERE uuid=?")) {
            ps.setString(1, player.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String v = rs.getString(1);
                    return v == null || v.isBlank() ? null : v;
                }
            }
        } catch (Exception exception) {
            plugin.getLogger().warning("getActiveChannel: " + exception.getMessage());
        }
        return null;
    }

    @Override
    public void setActiveChannel(UUID player, String channel) {
        upsertPref(player, "active_channel", channel);
    }

    @Override
    public Set<String> getListening(UUID player) {
        Set<String> out = new HashSet<>();
        try (PreparedStatement ps = c().prepareStatement(
                "SELECT listening FROM " + t("player_prefs") + " WHERE uuid=?")) {
            ps.setString(1, player.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String raw = rs.getString(1);
                    if (raw != null && !raw.isBlank()) {
                        for (String part : raw.split(",")) {
                            if (!part.isBlank()) {
                                out.add(part.trim().toLowerCase(Locale.ROOT));
                            }
                        }
                    }
                }
            }
        } catch (Exception exception) {
            plugin.getLogger().warning("getListening: " + exception.getMessage());
        }
        return out;
    }

    @Override
    public void setListening(UUID player, Set<String> channels) {
        String joined = String.join(",", channels == null ? Set.of() : channels);
        upsertPref(player, "listening", joined);
    }

    @Override
    public Set<String> getSpeaking(UUID player) {
        Set<String> out = new HashSet<>();
        try (PreparedStatement ps = c().prepareStatement(
                "SELECT speaking FROM " + t("player_prefs") + " WHERE uuid=?")) {
            ps.setString(1, player.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String raw = rs.getString(1);
                    if (raw != null && !raw.isBlank()) {
                        for (String part : raw.split(",")) {
                            if (!part.isBlank()) {
                                out.add(part.trim().toLowerCase(Locale.ROOT));
                            }
                        }
                    }
                }
            }
        } catch (Exception exception) {
            plugin.getLogger().warning("getSpeaking: " + exception.getMessage());
        }
        return out;
    }

    @Override
    public void setSpeaking(UUID player, Set<String> channels) {
        String joined = String.join(",", channels == null ? Set.of() : channels);
        upsertPref(player, "speaking", joined);
    }

    private void upsertPref(UUID player, String column, String value) {
        try {
            ensurePrefRow(player);
            try (PreparedStatement ps = c().prepareStatement(
                    "UPDATE " + t("player_prefs") + " SET " + column + "=? WHERE uuid=?")) {
                ps.setString(1, value);
                ps.setString(2, player.toString());
                ps.executeUpdate();
            }
        } catch (Exception exception) {
            plugin.getLogger().warning("upsertPref: " + exception.getMessage());
        }
    }

    private void ensurePrefRow(UUID player) throws Exception {
        try (PreparedStatement ps = c().prepareStatement(
                "SELECT uuid FROM " + t("player_prefs") + " WHERE uuid=?")) {
            ps.setString(1, player.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return;
                }
            }
        }
        try (PreparedStatement ps = c().prepareStatement(
                "INSERT INTO " + t("player_prefs") + " (uuid,active_channel,listening,equipped_title,complex_mode,ui_chest) VALUES (?,?,?,?,0,0)")) {
            ps.setString(1, player.toString());
            ps.setString(2, "global");
            ps.setString(3, "global");
            ps.setString(4, "");
            ps.executeUpdate();
        }
    }

    @Override
    public boolean isMuted(UUID viewer, UUID target) {
        try (PreparedStatement ps = c().prepareStatement(
                "SELECT 1 FROM " + t("mutes") + " WHERE viewer=? AND target=?")) {
            ps.setString(1, viewer.toString());
            ps.setString(2, target.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (Exception exception) {
            return false;
        }
    }

    @Override
    public void setMuted(UUID viewer, UUID target, boolean muted) {
        try {
            if (muted) {
                try (PreparedStatement ps = c().prepareStatement(
                        "INSERT " + (mysql ? "IGNORE" : "OR IGNORE") + " INTO " + t("mutes") + " (viewer,target) VALUES (?,?)")) {
                    ps.setString(1, viewer.toString());
                    ps.setString(2, target.toString());
                    ps.executeUpdate();
                }
            } else {
                try (PreparedStatement ps = c().prepareStatement(
                        "DELETE FROM " + t("mutes") + " WHERE viewer=? AND target=?")) {
                    ps.setString(1, viewer.toString());
                    ps.setString(2, target.toString());
                    ps.executeUpdate();
                }
            }
        } catch (Exception exception) {
            plugin.getLogger().warning("setMuted: " + exception.getMessage());
        }
    }

    @Override
    public Set<UUID> listMuted(UUID viewer) {
        Set<UUID> out = new HashSet<>();
        try (PreparedStatement ps = c().prepareStatement(
                "SELECT target FROM " + t("mutes") + " WHERE viewer=?")) {
            ps.setString(1, viewer.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    try {
                        out.add(UUID.fromString(rs.getString(1)));
                    } catch (IllegalArgumentException ignored) {
                    }
                }
            }
        } catch (Exception exception) {
            plugin.getLogger().warning("listMuted: " + exception.getMessage());
        }
        return out;
    }

    @Override
    public String getEquippedTitle(UUID player) {
        List<String> list = getEquippedTitles(player);
        return list.isEmpty() ? null : list.get(0);
    }

    @Override
    public void setEquippedTitle(UUID player, String titleId) {
        if (titleId == null || titleId.isBlank()) {
            setEquippedTitles(player, List.of());
        } else {
            setEquippedTitles(player, List.of(titleId.toLowerCase(Locale.ROOT)));
        }
    }

    @Override
    public List<String> getEquippedTitles(UUID player) {
        List<String> out = new ArrayList<>();
        try (PreparedStatement ps = c().prepareStatement(
                "SELECT equipped_title FROM " + t("player_prefs") + " WHERE uuid=?")) {
            ps.setString(1, player.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String v = rs.getString(1);
                    if (v != null && !v.isBlank()) {
                        for (String part : v.split("[,;|]")) {
                            String id = part.trim().toLowerCase(Locale.ROOT);
                            if (!id.isBlank() && !out.contains(id)) out.add(id);
                        }
                    }
                }
            }
        } catch (Exception exception) {
            plugin.getLogger().warning("getEquippedTitles: " + exception.getMessage());
        }
        return out;
    }

    @Override
    public void setEquippedTitles(UUID player, List<String> titleIds) {
        String joined = "";
        if (titleIds != null && !titleIds.isEmpty()) {
            List<String> clean = new ArrayList<>();
            for (String id : titleIds) {
                if (id == null || id.isBlank()) continue;
                String k = id.toLowerCase(Locale.ROOT);
                if (!clean.contains(k)) clean.add(k);
            }
            joined = String.join(",", clean);
        }
        upsertPref(player, "equipped_title", joined);
    }

    @Override
    public Set<String> ownedTitles(UUID player) {
        Set<String> out = new HashSet<>();
        try (PreparedStatement ps = c().prepareStatement(
                "SELECT title_id FROM " + t("player_titles") + " WHERE uuid=?")) {
            ps.setString(1, player.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(rs.getString(1).toLowerCase(Locale.ROOT));
                }
            }
        } catch (Exception exception) {
            plugin.getLogger().warning("ownedTitles: " + exception.getMessage());
        }
        out.addAll(timedTitles(player).keySet());
        return out;
    }

    @Override
    public Map<String, Long> timedTitles(UUID player) {
        Map<String, Long> out = new LinkedHashMap<>();
        try (PreparedStatement ps = c().prepareStatement(
                "SELECT title_id,expires_at FROM " + t("timed_titles") + " WHERE uuid=? AND expires_at>?")) {
            ps.setString(1, player.toString());
            ps.setLong(2, System.currentTimeMillis());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.put(rs.getString(1).toLowerCase(Locale.ROOT), rs.getLong(2));
            }
        } catch (Exception exception) { plugin.getLogger().warning("timedTitles: " + exception.getMessage()); }
        return out;
    }

    @Override
    public void grantTimedTitle(UUID player, String titleId, long expiresAt) {
        if (expiresAt <= 0) { grantTitle(player, titleId); return; }
        String id = titleId.toLowerCase(Locale.ROOT);
        String sql = mysql
                ? "INSERT INTO " + t("timed_titles") + " (uuid,title_id,expires_at) VALUES (?,?,?) ON DUPLICATE KEY UPDATE expires_at=GREATEST(expires_at,VALUES(expires_at))"
                : "INSERT INTO " + t("timed_titles") + " (uuid,title_id,expires_at) VALUES (?,?,?) ON CONFLICT(uuid,title_id) DO UPDATE SET expires_at=MAX(expires_at,excluded.expires_at)";
        try (PreparedStatement ps = c().prepareStatement(sql)) {
            ps.setString(1, player.toString()); ps.setString(2, id); ps.setLong(3, expiresAt); ps.executeUpdate();
        } catch (Exception exception) { plugin.getLogger().warning("grantTimedTitle: " + exception.getMessage()); }
    }

    @Override
    public void grantTitle(UUID player, String titleId) {
        try (PreparedStatement ps = c().prepareStatement(
                "INSERT " + (mysql ? "IGNORE" : "OR IGNORE") + " INTO " + t("player_titles") + " (uuid,title_id) VALUES (?,?)")) {
            ps.setString(1, player.toString());
            ps.setString(2, titleId.toLowerCase(Locale.ROOT));
            ps.executeUpdate();
        } catch (Exception exception) {
            plugin.getLogger().warning("grantTitle: " + exception.getMessage());
        }
    }

    @Override
    public void revokeTitle(UUID player, String titleId) {
        try (PreparedStatement ps = c().prepareStatement(
                "DELETE FROM " + t("player_titles") + " WHERE uuid=? AND title_id=?")) {
            ps.setString(1, player.toString());
            ps.setString(2, titleId.toLowerCase(Locale.ROOT));
            ps.executeUpdate();
        } catch (Exception exception) {
            plugin.getLogger().warning("revokeTitle: " + exception.getMessage());
        }
        try (PreparedStatement ps = c().prepareStatement(
                "DELETE FROM " + t("timed_titles") + " WHERE uuid=? AND title_id=?")) {
            ps.setString(1, player.toString()); ps.setString(2, titleId.toLowerCase(Locale.ROOT)); ps.executeUpdate();
        } catch (Exception exception) { plugin.getLogger().warning("revokeTimedTitle: " + exception.getMessage()); }
    }

    @Override
    public Map<String, TitleRow> listTitles() {
        Map<String, TitleRow> out = new LinkedHashMap<>();
        try (PreparedStatement ps = c().prepareStatement("SELECT id,display,hover,permission FROM " + t("titles"));
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String id = rs.getString(1).toLowerCase(Locale.ROOT);
                out.put(id, new TitleRow(id, rs.getString(2), rs.getString(3), rs.getString(4)));
            }
        } catch (Exception exception) {
            plugin.getLogger().warning("listTitles: " + exception.getMessage());
        }
        return out;
    }

    @Override
    public void upsertTitle(TitleRow row) {
        try (PreparedStatement ps = c().prepareStatement(
                mysql
                        ? "INSERT INTO " + t("titles") + " (id,display,hover,permission) VALUES (?,?,?,?) ON DUPLICATE KEY UPDATE display=VALUES(display),hover=VALUES(hover),permission=VALUES(permission)"
                        : "INSERT INTO " + t("titles") + " (id,display,hover,permission) VALUES (?,?,?,?) ON CONFLICT(id) DO UPDATE SET display=excluded.display,hover=excluded.hover,permission=excluded.permission")) {
            ps.setString(1, row.id().toLowerCase(Locale.ROOT));
            ps.setString(2, row.display());
            ps.setString(3, row.hover() == null ? "" : row.hover());
            ps.setString(4, row.permission() == null ? "" : row.permission());
            ps.executeUpdate();
        } catch (Exception exception) {
            plugin.getLogger().warning("upsertTitle: " + exception.getMessage());
        }
    }

    @Override
    public synchronized void deleteTitle(String id) {
        String key = id.toLowerCase(Locale.ROOT);
        try {
            var db = c();
            boolean oldAutoCommit = db.getAutoCommit();
            db.setAutoCommit(false);
            try {
                for (String table : List.of("player_titles", "timed_titles")) {
                    try (PreparedStatement ps = db.prepareStatement("DELETE FROM " + t(table) + " WHERE title_id=?")) {
                        ps.setString(1, key); ps.executeUpdate();
                    }
                }
                try (PreparedStatement ps = db.prepareStatement("DELETE FROM " + t("titles") + " WHERE id=?")) {
                    ps.setString(1, key); ps.executeUpdate();
                }
                try (PreparedStatement query = db.prepareStatement("SELECT uuid,equipped_title FROM " + t("player_prefs"));
                     ResultSet rows = query.executeQuery()) {
                    while (rows.next()) {
                        String raw = rows.getString(2);
                        if (raw == null || raw.isBlank()) continue;
                        String[] parts = raw.split("[,;|]");
                        List<String> remaining = new ArrayList<>();
                        for (String part : parts) {
                            String trimmed = part.trim();
                            if (!trimmed.equalsIgnoreCase(key) && !trimmed.isBlank()) remaining.add(trimmed);
                        }
                        if (remaining.size() == parts.length) continue;
                        try (PreparedStatement update = db.prepareStatement(
                                "UPDATE " + t("player_prefs") + " SET equipped_title=? WHERE uuid=?")) {
                            update.setString(1, String.join(",", remaining)); update.setString(2, rows.getString(1));
                            update.executeUpdate();
                        }
                    }
                }
                db.commit();
            } catch (Exception failure) { db.rollback(); throw failure; }
            finally { db.setAutoCommit(oldAutoCommit); }
        } catch (Exception exception) {
            plugin.getLogger().warning("deleteTitle: " + exception.getMessage());
            throw new IllegalStateException("删除头衔失败", exception);
        }
    }

    @Override
    public synchronized long titleCoins(UUID player) {
        try (PreparedStatement ps = c().prepareStatement("SELECT balance FROM " + t("title_coins") + " WHERE uuid=?")) {
            ps.setString(1, player.toString());
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? rs.getLong(1) : 0; }
        } catch (Exception exception) {
            throw new IllegalStateException("读取称号币失败", exception);
        }
    }

    @Override
    public synchronized boolean changeTitleCoins(UUID player, long delta) {
        if (delta == 0) return true;
        try {
            Connection db = c();
            boolean oldAutoCommit = db.getAutoCommit();
            db.setAutoCommit(false);
            try {
                try (PreparedStatement ensure = db.prepareStatement(mysql
                        ? "INSERT IGNORE INTO " + t("title_coins") + " (uuid,balance) VALUES (?,0)"
                        : "INSERT OR IGNORE INTO " + t("title_coins") + " (uuid,balance) VALUES (?,0)")) {
                    ensure.setString(1, player.toString());
                    ensure.executeUpdate();
                }
                long current = 0;
                try (PreparedStatement ps = db.prepareStatement("SELECT balance FROM " + t("title_coins")
                        + " WHERE uuid=?" + (mysql ? " FOR UPDATE" : ""))) {
                    ps.setString(1, player.toString());
                    try (ResultSet rs = ps.executeQuery()) { if (rs.next()) current = rs.getLong(1); }
                }
                long next;
                try { next = Math.addExact(current, delta); }
                catch (ArithmeticException overflow) { db.rollback(); return false; }
                if (next < 0) { db.rollback(); return false; }
                try (PreparedStatement ps = db.prepareStatement(mysql
                        ? "INSERT INTO " + t("title_coins") + " (uuid,balance) VALUES (?,?) ON DUPLICATE KEY UPDATE balance=VALUES(balance)"
                        : "INSERT INTO " + t("title_coins") + " (uuid,balance) VALUES (?,?) ON CONFLICT(uuid) DO UPDATE SET balance=excluded.balance")) {
                    ps.setString(1, player.toString()); ps.setLong(2, next); ps.executeUpdate();
                }
                db.commit();
                return true;
            } catch (Exception failure) {
                db.rollback();
                throw failure;
            } finally { db.setAutoCommit(oldAutoCommit); }
        } catch (Exception exception) {
            throw new IllegalStateException("修改称号币失败", exception);
        }
    }

    @Override
    public List<String> extraFilterWords() {
        List<String> out = new ArrayList<>();
        try (PreparedStatement ps = c().prepareStatement("SELECT word FROM " + t("filter_words"));
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                out.add(rs.getString(1));
            }
        } catch (Exception exception) {
            plugin.getLogger().warning("extraFilterWords: " + exception.getMessage());
        }
        return out;
    }

    @Override
    public void addFilterWord(String word) {
        try (PreparedStatement ps = c().prepareStatement(
                "INSERT " + (mysql ? "IGNORE" : "OR IGNORE") + " INTO " + t("filter_words") + " (word) VALUES (?)")) {
            ps.setString(1, word);
            ps.executeUpdate();
        } catch (Exception exception) {
            plugin.getLogger().warning("addFilterWord: " + exception.getMessage());
        }
    }

    @Override
    public void removeFilterWord(String word) {
        try (PreparedStatement ps = c().prepareStatement("DELETE FROM " + t("filter_words") + " WHERE word=?")) {
            ps.setString(1, word);
            ps.executeUpdate();
        } catch (Exception exception) {
            plugin.getLogger().warning("removeFilterWord: " + exception.getMessage());
        }
    }

    @Override
    public long getShoutCooldown(UUID player, String megaphoneId) {
        try (PreparedStatement ps = c().prepareStatement(
                "SELECT until_ms FROM " + t("shout_cooldown") + " WHERE uuid=? AND mega_id=?")) {
            ps.setString(1, player.toString());
            ps.setString(2, megaphoneId.toLowerCase(Locale.ROOT));
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getLong(1);
                }
            }
        } catch (Exception exception) {
            plugin.getLogger().warning("getShoutCooldown: " + exception.getMessage());
        }
        return 0L;
    }

    @Override
    public void setShoutCooldown(UUID player, String megaphoneId, long untilMs) {
        try (PreparedStatement ps = c().prepareStatement(
                mysql
                        ? "INSERT INTO " + t("shout_cooldown") + " (uuid,mega_id,until_ms) VALUES (?,?,?) ON DUPLICATE KEY UPDATE until_ms=VALUES(until_ms)"
                        : "INSERT INTO " + t("shout_cooldown") + " (uuid,mega_id,until_ms) VALUES (?,?,?) ON CONFLICT(uuid,mega_id) DO UPDATE SET until_ms=excluded.until_ms")) {
            ps.setString(1, player.toString());
            ps.setString(2, megaphoneId.toLowerCase(Locale.ROOT));
            ps.setLong(3, untilMs);
            ps.executeUpdate();
        } catch (Exception exception) {
            plugin.getLogger().warning("setShoutCooldown: " + exception.getMessage());
        }
    }

    @Override
    public boolean isComplexMode(UUID player) {
        try (PreparedStatement ps = c().prepareStatement(
                "SELECT complex_mode FROM " + t("player_prefs") + " WHERE uuid=?")) {
            ps.setString(1, player.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getInt(1) == 1;
            }
        } catch (Exception exception) {
            return false;
        }
    }

    @Override
    public void setComplexMode(UUID player, boolean complex) {
        try {
            ensurePrefRow(player);
            try (PreparedStatement ps = c().prepareStatement(
                    "UPDATE " + t("player_prefs") + " SET complex_mode=? WHERE uuid=?")) {
                ps.setInt(1, complex ? 1 : 0);
                ps.setString(2, player.toString());
                ps.executeUpdate();
            }
        } catch (Exception exception) {
            plugin.getLogger().warning("setComplexMode: " + exception.getMessage());
        }
    }

    @Override
    public boolean isUiChest(UUID player) {
        try (PreparedStatement ps = c().prepareStatement(
                "SELECT ui_chest FROM " + t("player_prefs") + " WHERE uuid=?")) {
            ps.setString(1, player.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getInt(1) == 1;
            }
        } catch (Exception exception) {
            return false;
        }
    }

    @Override
    public void setUiChest(UUID player, boolean chest) {
        try {
            ensurePrefRow(player);
            try (PreparedStatement ps = c().prepareStatement(
                    "UPDATE " + t("player_prefs") + " SET ui_chest=? WHERE uuid=?")) {
                ps.setInt(1, chest ? 1 : 0);
                ps.setString(2, player.toString());
                ps.executeUpdate();
            }
        } catch (Exception exception) {
            plugin.getLogger().warning("setUiChest: " + exception.getMessage());
        }
    }

    @Override
    public Map<String, ChannelRow> listCustomChannels() {
        Map<String, ChannelRow> out = new LinkedHashMap<>();
        try (PreparedStatement ps = c().prepareStatement(
                "SELECT id,display,permission,listen_default,cross_server,is_private,password,owner_uuid FROM " + t("channels"));
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String id = rs.getString(1).toLowerCase(Locale.ROOT);
                String pass = "";
                boolean priv = false;
                String owner = "";
                try { priv = rs.getInt("is_private") == 1; pass = rs.getString("password"); } catch (Exception ignored) {}
                try { owner = rs.getString("owner_uuid"); } catch (Exception ignored) {}
                out.put(id, new ChannelRow(id, rs.getString(2), rs.getString(3),
                        rs.getInt(4) == 1, rs.getInt(5) == 1, priv, pass == null ? "" : pass,
                        owner == null ? "" : owner));
            }
        } catch (Exception exception) {
            // 旧库无 owner_uuid 列时退回
            try (PreparedStatement ps = c().prepareStatement(
                    "SELECT id,display,permission,listen_default,cross_server,is_private,password FROM " + t("channels"));
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String id = rs.getString(1).toLowerCase(Locale.ROOT);
                    String pass = "";
                    boolean priv = false;
                    try { priv = rs.getInt("is_private") == 1; pass = rs.getString("password"); } catch (Exception ignored) {}
                    out.put(id, new ChannelRow(id, rs.getString(2), rs.getString(3),
                            rs.getInt(4) == 1, rs.getInt(5) == 1, priv, pass == null ? "" : pass, ""));
                }
            } catch (Exception e2) {
                plugin.getLogger().warning("listCustomChannels: " + e2.getMessage());
            }
        }
        return out;
    }

    @Override
    public void upsertChannel(ChannelRow row) {
        try (PreparedStatement ps = c().prepareStatement(
                mysql
                        ? "INSERT INTO " + t("channels") + " (id,display,permission,listen_default,cross_server,is_private,password,owner_uuid) VALUES (?,?,?,?,?,?,?,?) ON DUPLICATE KEY UPDATE display=VALUES(display),permission=VALUES(permission),listen_default=VALUES(listen_default),cross_server=VALUES(cross_server),is_private=VALUES(is_private),password=VALUES(password),owner_uuid=VALUES(owner_uuid)"
                        : "INSERT INTO " + t("channels") + " (id,display,permission,listen_default,cross_server,is_private,password,owner_uuid) VALUES (?,?,?,?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET display=excluded.display,permission=excluded.permission,listen_default=excluded.listen_default,cross_server=excluded.cross_server,is_private=excluded.is_private,password=excluded.password,owner_uuid=excluded.owner_uuid")) {
            ps.setString(1, row.id().toLowerCase(Locale.ROOT));
            ps.setString(2, row.display());
            ps.setString(3, row.permission() == null ? "" : row.permission());
            ps.setInt(4, row.listenDefault() ? 1 : 0);
            ps.setInt(5, row.crossServer() ? 1 : 0);
            ps.setInt(6, row.isPrivate() ? 1 : 0);
            ps.setString(7, row.password() == null ? "" : row.password());
            ps.setString(8, row.ownerUuid() == null ? "" : row.ownerUuid());
            ps.executeUpdate();
        } catch (Exception exception) {
            plugin.getLogger().warning("upsertChannel: " + exception.getMessage());
        }
    }

    @Override
    public synchronized void deleteChannel(String id) {
        String key = id.toLowerCase(Locale.ROOT);
        try {
            Connection db = c();
            for (String table : List.of("channel_access", "channel_staff", "channel_bans")) {
                try (PreparedStatement ps = db.prepareStatement("DELETE FROM " + t(table) + " WHERE channel=?")) {
                    ps.setString(1, key);
                    ps.executeUpdate();
                } catch (Exception ignored) {
                }
            }
            try (PreparedStatement ps = db.prepareStatement("DELETE FROM " + t("channels") + " WHERE id=?")) {
                ps.setString(1, key);
                ps.executeUpdate();
            }
        } catch (Exception exception) {
            plugin.getLogger().warning("deleteChannel: " + exception.getMessage());
        }
    }

    @Override
    public void addHistory(String channel, String sender, String uuid, String message, long time) {
        try (PreparedStatement ps = c().prepareStatement(
                "INSERT INTO " + t("history") + " (channel,sender,uuid,message,time_ms) VALUES (?,?,?,?,?)")) {
            ps.setString(1, channel);
            ps.setString(2, sender);
            ps.setString(3, uuid);
            ps.setString(4, message);
            ps.setLong(5, time);
            ps.executeUpdate();
        } catch (Exception exception) {
            plugin.getLogger().fine("addHistory: " + exception.getMessage());
        }
        try (PreparedStatement ps = c().prepareStatement(
                "DELETE FROM " + t("history") + " WHERE id NOT IN (SELECT id FROM (SELECT id FROM "
                        + t("history") + " ORDER BY id DESC LIMIT " + plugin.settings().historyKeep() + ") x)")) {
            if (!mysql) {
                // sqlite simpler prune
            }
            ps.executeUpdate();
        } catch (Exception ignored) {
        }
    }

    @Override
    public List<HistoryRow> history(String channel, int limit) {
        List<HistoryRow> out = new ArrayList<>();
        String sql = channel == null || channel.isBlank()
                ? "SELECT channel,sender,uuid,message,time_ms FROM " + t("history") + " ORDER BY id DESC LIMIT ?"
                : "SELECT channel,sender,uuid,message,time_ms FROM " + t("history") + " WHERE channel=? ORDER BY id DESC LIMIT ?";
        try (PreparedStatement ps = c().prepareStatement(sql)) {
            if (channel == null || channel.isBlank()) {
                ps.setInt(1, Math.max(1, limit));
            } else {
                ps.setString(1, channel.toLowerCase(Locale.ROOT));
                ps.setInt(2, Math.max(1, limit));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new HistoryRow(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getLong(5)));
                }
            }
        } catch (Exception exception) {
            plugin.getLogger().warning("history: " + exception.getMessage());
        }
        return out;
    }

    @Override
    public void addReport(ReportRow row) {
        try (PreparedStatement ps = c().prepareStatement(
                "INSERT INTO " + t("reports")
                        + " (time_ms,server,reporter,reporter_uuid,target,target_uuid,reason) VALUES (?,?,?,?,?,?,?)")) {
            ps.setLong(1, row.time());
            ps.setString(2, row.server() == null ? "" : row.server());
            ps.setString(3, row.reporter() == null ? "" : row.reporter());
            ps.setString(4, row.reporterUuid() == null ? "" : row.reporterUuid());
            ps.setString(5, row.target() == null ? "" : row.target());
            ps.setString(6, row.targetUuid() == null ? "" : row.targetUuid());
            ps.setString(7, row.reason() == null ? "" : row.reason());
            ps.executeUpdate();
        } catch (Exception exception) {
            plugin.getLogger().warning("addReport: " + exception.getMessage());
        }
        int keep = Math.max(20, plugin.settings().reportKeep());
        try (PreparedStatement ps = c().prepareStatement(
                "DELETE FROM " + t("reports") + " WHERE id NOT IN (SELECT id FROM (SELECT id FROM "
                        + t("reports") + " ORDER BY id DESC LIMIT " + keep + ") x)")) {
            ps.executeUpdate();
        } catch (Exception ignored) {
        }
    }

    @Override
    public List<ReportRow> reports(int limit) {
        List<ReportRow> out = new ArrayList<>();
        try (PreparedStatement ps = c().prepareStatement(
                "SELECT id,time_ms,server,reporter,reporter_uuid,target,target_uuid,reason FROM " + t("reports")
                        + " ORDER BY id DESC LIMIT ?")) {
            ps.setInt(1, Math.max(1, limit));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new ReportRow(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4),
                            rs.getString(5), rs.getString(6), rs.getString(7), rs.getString(8)));
                }
            }
        } catch (Exception exception) {
            plugin.getLogger().warning("reports: " + exception.getMessage());
        }
        return out;
    }

    @Override
    public int countReports() {
        try (PreparedStatement ps = c().prepareStatement("SELECT COUNT(*) FROM " + t("reports"));
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        } catch (Exception exception) {
            plugin.getLogger().warning("countReports: " + exception.getMessage());
            return 0;
        }
    }

    @Override
    public String getNickname(UUID player) {        try (PreparedStatement ps = c().prepareStatement("SELECT nick FROM " + t("nicknames") + " WHERE uuid=?")) {
            ps.setString(1, player.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String n = rs.getString(1);
                    return n == null || n.isBlank() ? null : n;
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    @Override
    public void setNickname(UUID player, String nick) {
        try (PreparedStatement ps = c().prepareStatement(
                mysql ? "INSERT INTO " + t("nicknames") + " (uuid,nick) VALUES (?,?) ON DUPLICATE KEY UPDATE nick=VALUES(nick)"
                        : "INSERT INTO " + t("nicknames") + " (uuid,nick) VALUES (?,?) ON CONFLICT(uuid) DO UPDATE SET nick=excluded.nick")) {
            ps.setString(1, player.toString());
            ps.setString(2, nick == null ? "" : nick);
            ps.executeUpdate();
        } catch (Exception e) {
            plugin.getLogger().warning("setNickname: " + e.getMessage());
        }
    }

    @Override
    public int getChatCount(UUID player) {
        try (PreparedStatement ps = c().prepareStatement("SELECT cnt FROM " + t("chat_counts") + " WHERE uuid=?")) {
            ps.setString(1, player.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        } catch (Exception e) { return 0; }
    }

    @Override
    public synchronized int addChatCount(UUID player, int delta) {
        try (PreparedStatement ps = c().prepareStatement(
                mysql ? "INSERT INTO " + t("chat_counts") + " (uuid,cnt) VALUES (?,?) ON DUPLICATE KEY UPDATE cnt=cnt+VALUES(cnt)"
                        : "INSERT INTO " + t("chat_counts") + " (uuid,cnt) VALUES (?,?) ON CONFLICT(uuid) DO UPDATE SET cnt=cnt+excluded.cnt")) {
            ps.setString(1, player.toString());
            ps.setInt(2, delta);
            ps.executeUpdate();
        } catch (Exception e) {
            plugin.getLogger().warning("addChatCount: " + e.getMessage());
        }
        return getChatCount(player);
    }

    @Override
    public boolean isChatBanned(UUID player) {
        try (PreparedStatement ps = c().prepareStatement("SELECT 1 FROM " + t("chat_bans") + " WHERE uuid=?")) {
            ps.setString(1, player.toString());
            try (ResultSet rs = ps.executeQuery()) { return rs.next(); }
        } catch (Exception e) { return false; }
    }

    @Override
    public void setChatBanned(UUID player, boolean banned) {
        try {
            if (banned) {
                try (PreparedStatement ps = c().prepareStatement(
                        "INSERT " + (mysql ? "IGNORE" : "OR IGNORE") + " INTO " + t("chat_bans") + " (uuid) VALUES (?)")) {
                    ps.setString(1, player.toString());
                    ps.executeUpdate();
                }
            } else {
                try (PreparedStatement ps = c().prepareStatement("DELETE FROM " + t("chat_bans") + " WHERE uuid=?")) {
                    ps.setString(1, player.toString());
                    ps.executeUpdate();
                }
            }
        } catch (Exception e) {
            plugin.getLogger().warning("setChatBanned: " + e.getMessage());
        }
    }

    @Override
    public boolean isChannelBanned(UUID player, String channel) {
        try (PreparedStatement ps = c().prepareStatement(
                "SELECT 1 FROM " + t("channel_bans") + " WHERE uuid=? AND channel=?")) {
            ps.setString(1, player.toString());
            ps.setString(2, channel.toLowerCase(Locale.ROOT));
            try (ResultSet rs = ps.executeQuery()) { return rs.next(); }
        } catch (Exception e) { return false; }
    }

    @Override
    public void setChannelBanned(UUID player, String channel, boolean banned) {
        try {
            if (banned) {
                try (PreparedStatement ps = c().prepareStatement(
                        "INSERT " + (mysql ? "IGNORE" : "OR IGNORE") + " INTO " + t("channel_bans") + " (uuid,channel) VALUES (?,?)")) {
                    ps.setString(1, player.toString());
                    ps.setString(2, channel.toLowerCase(Locale.ROOT));
                    ps.executeUpdate();
                }
            } else {
                try (PreparedStatement ps = c().prepareStatement(
                        "DELETE FROM " + t("channel_bans") + " WHERE uuid=? AND channel=?")) {
                    ps.setString(1, player.toString());
                    ps.setString(2, channel.toLowerCase(Locale.ROOT));
                    ps.executeUpdate();
                }
            }
        } catch (Exception e) {
            plugin.getLogger().warning("setChannelBanned: " + e.getMessage());
        }
    }

    @Override
    public boolean hasChannelAccess(UUID player, String channel) {
        try (PreparedStatement ps = c().prepareStatement(
                "SELECT 1 FROM " + t("channel_access") + " WHERE uuid=? AND channel=?")) {
            ps.setString(1, player.toString());
            ps.setString(2, channel.toLowerCase(Locale.ROOT));
            try (ResultSet rs = ps.executeQuery()) { return rs.next(); }
        } catch (Exception e) { return false; }
    }

    @Override
    public void grantChannelAccess(UUID player, String channel) {
        try (PreparedStatement ps = c().prepareStatement(
                "INSERT " + (mysql ? "IGNORE" : "OR IGNORE") + " INTO " + t("channel_access") + " (uuid,channel) VALUES (?,?)")) {
            ps.setString(1, player.toString());
            ps.setString(2, channel.toLowerCase(Locale.ROOT));
            ps.executeUpdate();
        } catch (Exception e) {
            plugin.getLogger().warning("grantChannelAccess: " + e.getMessage());
        }
    }

    @Override
    public void revokeChannelAccess(UUID player, String channel) {
        try (PreparedStatement ps = c().prepareStatement(
                "DELETE FROM " + t("channel_access") + " WHERE uuid=? AND channel=?")) {
            ps.setString(1, player.toString());
            ps.setString(2, channel.toLowerCase(Locale.ROOT));
            ps.executeUpdate();
        } catch (Exception e) {
            plugin.getLogger().warning("revokeChannelAccess: " + e.getMessage());
        }
    }

    @Override
    public String getChannelOwner(String channel) {
        try (PreparedStatement ps = c().prepareStatement(
                "SELECT owner_uuid FROM " + t("channels") + " WHERE id=?")) {
            ps.setString(1, channel.toLowerCase(Locale.ROOT));
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String v = rs.getString(1);
                    return v == null || v.isBlank() ? null : v;
                }
            }
        } catch (Exception e) {
            return null;
        }
        return null;
    }

    @Override
    public void setChannelOwner(String channel, UUID owner) {
        try (PreparedStatement ps = c().prepareStatement(
                "UPDATE " + t("channels") + " SET owner_uuid=? WHERE id=?")) {
            ps.setString(1, owner == null ? "" : owner.toString());
            ps.setString(2, channel.toLowerCase(Locale.ROOT));
            ps.executeUpdate();
        } catch (Exception e) {
            plugin.getLogger().warning("setChannelOwner: " + e.getMessage());
        }
    }

    @Override
    public Set<UUID> getChannelAdmins(String channel) {
        Set<UUID> out = new HashSet<>();
        try (PreparedStatement ps = c().prepareStatement(
                "SELECT uuid FROM " + t("channel_staff") + " WHERE channel=? AND role='admin'")) {
            ps.setString(1, channel.toLowerCase(Locale.ROOT));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    try {
                        out.add(UUID.fromString(rs.getString(1)));
                    } catch (Exception ignored) {
                    }
                }
            }
        } catch (Exception e) {
            plugin.getLogger().warning("getChannelAdmins: " + e.getMessage());
        }
        return out;
    }

    @Override
    public void setChannelAdmin(String channel, UUID player, boolean admin) {
        try {
            if (admin) {
                try (PreparedStatement ps = c().prepareStatement(
                        "INSERT " + (mysql ? "IGNORE" : "OR IGNORE") + " INTO " + t("channel_staff")
                                + " (channel,uuid,role) VALUES (?,?, 'admin')")) {
                    ps.setString(1, channel.toLowerCase(Locale.ROOT));
                    ps.setString(2, player.toString());
                    ps.executeUpdate();
                }
            } else {
                try (PreparedStatement ps = c().prepareStatement(
                        "DELETE FROM " + t("channel_staff") + " WHERE channel=? AND uuid=?")) {
                    ps.setString(1, channel.toLowerCase(Locale.ROOT));
                    ps.setString(2, player.toString());
                    ps.executeUpdate();
                }
            }
        } catch (Exception e) {
            plugin.getLogger().warning("setChannelAdmin: " + e.getMessage());
        }
    }
    @Override
    public void requestFriend(UUID owner, UUID target) {
        friendWrite(owner, target, "pending");
    }

    @Override
    public void acceptFriend(UUID owner, UUID target) {
        friendWrite(owner, target, "accepted");
        friendWrite(target, owner, "accepted");
    }

    @Override
    public void removeFriend(UUID owner, UUID target) {
        try (PreparedStatement ps = c().prepareStatement(
                "DELETE FROM " + t("friends") + " WHERE (owner=? AND target=?) OR (owner=? AND target=?)")) {
            ps.setString(1, owner.toString()); ps.setString(2, target.toString());
            ps.setString(3, target.toString()); ps.setString(4, owner.toString());
            ps.executeUpdate();
        } catch (Exception e) { throw new IllegalStateException("保存好友失败", e); }
    }

    @Override public Set<UUID> friends(UUID owner) { return friendRead("owner=? AND status='accepted'", owner); }
    @Override public Set<UUID> friendRequests(UUID target) { return friendRead("target=? AND status='pending'", target); }

    private Set<UUID> friendRead(String condition, UUID player) {
        Set<UUID> out = new HashSet<>();
        String column = condition.startsWith("target") ? "owner" : "target";
        try (PreparedStatement ps = c().prepareStatement(
                "SELECT " + column + " FROM " + t("friends") + " WHERE " + condition)) {
            ps.setString(1, player.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(UUID.fromString(rs.getString(1)));
            }
        } catch (Exception e) { throw new IllegalStateException("读取好友失败", e); }
        return out;
    }

    private void friendWrite(UUID owner, UUID target, String status) {
        String sql = mysql
                ? "INSERT INTO " + t("friends") + " (owner,target,status) VALUES (?,?,?) ON DUPLICATE KEY UPDATE status=VALUES(status)"
                : "INSERT INTO " + t("friends") + " (owner,target,status) VALUES (?,?,?) ON CONFLICT(owner,target) DO UPDATE SET status=excluded.status";
        try (PreparedStatement ps = c().prepareStatement(sql)) {
            ps.setString(1, owner.toString()); ps.setString(2, target.toString()); ps.setString(3, status);
            ps.executeUpdate();
        } catch (Exception e) { throw new IllegalStateException("保存好友失败", e); }
    }

    @Override public long addMail(UUID target, String sender, String message) {
        try (PreparedStatement ps = c().prepareStatement("INSERT INTO " + t("mail")
                + " (target,sender,body,time_ms,is_read) VALUES (?,?,?,?,0)", Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, target.toString()); ps.setString(2, sender); ps.setString(3, message);
            ps.setLong(4, System.currentTimeMillis()); ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) { return rs.next() ? rs.getLong(1) : 0L; }
        } catch (Exception e) { throw new IllegalStateException("保存消息失败", e); }
    }

    @Override public List<MailRow> mail(UUID target, int limit) {
        List<MailRow> out = new ArrayList<>();
        try (PreparedStatement ps = c().prepareStatement("SELECT id,time_ms,sender,body,is_read FROM " + t("mail")
                + " WHERE target=? ORDER BY id DESC LIMIT ?")) {
            ps.setString(1, target.toString()); ps.setInt(2, Math.max(1, Math.min(limit, 100)));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(new MailRow(rs.getLong(1), rs.getLong(2), rs.getString(3),
                        rs.getString(4), rs.getInt(5) != 0));
            }
        } catch (Exception e) { throw new IllegalStateException("读取消息失败", e); }
        return out;
    }

    @Override public int unreadMail(UUID target) {
        try (PreparedStatement ps = c().prepareStatement("SELECT COUNT(*) FROM " + t("mail")
                + " WHERE target=? AND is_read=0")) {
            ps.setString(1, target.toString());
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? rs.getInt(1) : 0; }
        } catch (Exception e) { throw new IllegalStateException("读取未读数失败", e); }
    }

    @Override public void readMail(UUID target, long id) {
        try (PreparedStatement ps = c().prepareStatement("UPDATE " + t("mail")
                + " SET is_read=1 WHERE id=? AND target=?")) {
            ps.setLong(1, id); ps.setString(2, target.toString()); ps.executeUpdate();
        } catch (Exception e) { throw new IllegalStateException("标记已读失败", e); }
    }
}
