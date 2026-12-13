package dev.rong.backup;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.LinkOption;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Files plus a consistent SQLite VACUUM snapshot; optional MySQL logical dump. */
public final class BackupService {
    private final JavaPlugin plugin;
    private ScheduledTask task;
    private final AtomicBoolean busy = new AtomicBoolean(false);

    public BackupService(JavaPlugin plugin) { this.plugin = plugin; }

    public void start() {
        stop();
        if (!plugin.getConfig().getBoolean("backup.enabled", false)) return;
        long minutes = Math.max(10, plugin.getConfig().getLong("backup.interval-minutes", 1440));
        task = Bukkit.getAsyncScheduler().runAtFixedRate(plugin, t -> backup(), minutes, minutes, TimeUnit.MINUTES);
    }

    public void stop() {
        if (task != null) {
            try { task.cancel(); } catch (Throwable ignored) {}
            task = null;
        }
    }

    public void backup() {
        if (!busy.compareAndSet(false, true)) return;
        Bukkit.getAsyncScheduler().runNow(plugin, t -> {
            try { snapshot(); }
            catch (Exception ex) { plugin.getLogger().warning("自动备份失败: " + ex.getMessage()); }
            finally { busy.set(false); }
        });
    }

    private void snapshot() throws Exception {
        File folder = plugin.getDataFolder();
        Path root = folder.toPath().toRealPath();
        Path backupDir = root.resolve("backUp");
        if (Files.isSymbolicLink(backupDir)) throw new IllegalStateException("备份目录不能是符号链接");
        Files.createDirectories(backupDir);
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS"));
        Path temporary = backupDir.resolve("backup-" + stamp + ".zip.part");
        Path output = backupDir.resolve("backup-" + stamp + ".zip");
        String storage = plugin.getConfig().getString("storage.type", "yaml");
        String sqliteName = plugin.getName().equalsIgnoreCase("GoodChat")
                ? plugin.getConfig().getString("storage.sqlite-file", "goodchat.db")
                : plugin.getConfig().getString("storage.sqlite.file", "data.db");
        Path sqliteSnapshot = backupDir.resolve(".sqlite-snapshot-" + stamp + ".db");
        Path mysqlSnapshot = backupDir.resolve(".mysql-snapshot-" + stamp + ".sql");
        try {
            if (storage.equalsIgnoreCase("sqlite")) {
                Path database = root.resolve(sqliteName).normalize();
                if (!database.startsWith(root) || Files.isSymbolicLink(database) || !Files.isRegularFile(database))
                    throw new IllegalStateException("SQLite 文件无效");
                try (var connection = DriverManager.getConnection("jdbc:sqlite:" + database);
                     Statement st = connection.createStatement()) {
                    st.execute("VACUUM INTO '" + sqliteSnapshot.toString().replace("'", "''") + "'");
                }
            } else if (storage.equalsIgnoreCase("mysql")) {
                dumpMysql(mysqlSnapshot);
            }
            try (OutputStream out = Files.newOutputStream(temporary); ZipOutputStream zip = new ZipOutputStream(out)) {
                try (var paths = Files.walk(root)) {
                    for (Path file : paths.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)).toList()) {
                        if (file.startsWith(backupDir) || storage.equalsIgnoreCase("sqlite") && file.equals(root.resolve(sqliteName).normalize())
                                || file.getFileName().toString().endsWith("-wal")
                                || file.getFileName().toString().endsWith("-shm")) continue;
                        zip.putNextEntry(new ZipEntry(root.relativize(file).toString().replace(File.separatorChar, '/')));
                        Files.copy(file, zip);
                        zip.closeEntry();
                    }
                }
                if (Files.exists(sqliteSnapshot)) add(zip, sqliteSnapshot, "database.sqlite");
                if (Files.exists(mysqlSnapshot)) add(zip, mysqlSnapshot, "database.sql");
            }
            Files.move(temporary, output);
            int keep = Math.max(1, plugin.getConfig().getInt("backup.keep", 7));
            List<Path> old = new ArrayList<>();
            try (var paths = Files.list(backupDir)) {
                old.addAll(paths.filter(p -> p.getFileName().toString().endsWith(".zip"))
                        .sorted(Comparator.comparing(Path::toString).reversed()).toList());
            }
            for (int i = keep; i < old.size(); i++) Files.deleteIfExists(old.get(i));
            plugin.getLogger().info("备份已创建: " + output.getFileName());
        } finally {
            Files.deleteIfExists(sqliteSnapshot);
            Files.deleteIfExists(mysqlSnapshot);
            Files.deleteIfExists(temporary);
        }
    }

    private static void add(ZipOutputStream zip, Path file, String name) throws Exception {
        zip.putNextEntry(new ZipEntry(name)); Files.copy(file, zip); zip.closeEntry();
    }

    private void dumpMysql(Path target) throws Exception {
        var config = plugin.getConfig();
        String root = "storage.mysql.";
        String database = config.getString(root + "database", "");
        if (database == null || !database.matches("[A-Za-z0-9_-]{1,64}")) throw new IllegalStateException("MySQL 数据库名无效");
        String prefix = plugin.getName().equalsIgnoreCase("GoodChat")
                ? config.getString("storage.table-prefix", "goodchat_")
                : config.getString(root + "table-prefix", "goodban_");
        if (prefix == null || !prefix.matches("[A-Za-z0-9_]{1,32}")) throw new IllegalStateException("MySQL 表前缀无效");
        List<String> tables = new ArrayList<>();
        try (var connection = DriverManager.getConnection("jdbc:mysql://" + config.getString(root + "host", "127.0.0.1")
                + ":" + config.getInt(root + "port", 3306) + "/" + database,
                config.getString(root + "user", "root"), config.getString(root + "password", ""));
             ResultSet found = connection.getMetaData().getTables(database, null, prefix + "%", new String[]{"TABLE"})) {
            while (found.next()) {
                String name = found.getString("TABLE_NAME");
                if (name.startsWith(prefix) && name.matches("[A-Za-z0-9_]{1,128}")) tables.add(name);
            }
        }
        if (tables.isEmpty()) throw new IllegalStateException("未找到插件 MySQL 数据表");
        List<String> cmd = new ArrayList<>(List.of(config.getString("backup.mysqldump", "mysqldump"),
                "--single-transaction", "--triggers", "--result-file=" + target,
                "--host=" + config.getString(root + "host", "127.0.0.1"),
                "--port=" + config.getInt(root + "port", 3306),
                "--user=" + config.getString(root + "user", "root"), database, "--tables"));
        cmd.addAll(tables);
        ProcessBuilder builder = new ProcessBuilder(cmd).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD);
        builder.environment().put("MYSQL_PWD", config.getString(root + "password", ""));
        Process process = builder.start();
        if (!process.waitFor(120, TimeUnit.SECONDS)) { process.destroyForcibly(); throw new IllegalStateException("mysqldump 超时"); }
        if (process.exitValue() != 0 || !Files.isRegularFile(target))
            throw new IllegalStateException("mysqldump 失败，退出码 " + process.exitValue());
    }
}
