package me.execute.advancedfriends.storage;

import me.execute.advancedfriends.AdvancedFriends;
import org.bukkit.Bukkit;

import java.io.File;
import java.sql.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;

/**
 * SQLite implementation of the Database interface.
 * Uses WAL journal mode for improved concurrent read performance.
 * All write operations are asynchronous (off the main thread).
 */
public class SQLite implements Database {

    private final AdvancedFriends plugin;
    private Connection connection;

    public SQLite(AdvancedFriends plugin) {
        this.plugin = plugin;
    }

    @Override
    public void initialize() {
        File dataFolder = plugin.getDataFolder();
        if (!dataFolder.exists()) {
            dataFolder.mkdirs();
        }

        File dbFile = new File(dataFolder, "friends.db");

        try {
            // Load the relocated SQLite driver
            Class.forName("me.execute.advancedfriends.libs.sqlite.JDBC");
            connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());

            try (Statement stmt = connection.createStatement()) {
                // Enable WAL mode for better concurrency
                stmt.execute("PRAGMA journal_mode=WAL;");
                stmt.execute("PRAGMA foreign_keys=ON;");

                // Friends table — stores directional pairs; we insert both directions
                stmt.execute("""
                    CREATE TABLE IF NOT EXISTS friends (
                        player_uuid TEXT NOT NULL,
                        friend_uuid TEXT NOT NULL,
                        since       INTEGER NOT NULL DEFAULT (strftime('%s','now')),
                        PRIMARY KEY (player_uuid, friend_uuid)
                    );
                """);

                // Index for fast lookups
                stmt.execute("""
                    CREATE INDEX IF NOT EXISTS idx_friends_player
                        ON friends (player_uuid);
                """);

                // Settings table — stores per-player boolean toggles
                stmt.execute("""
                    CREATE TABLE IF NOT EXISTS player_settings (
                        player_uuid TEXT    NOT NULL,
                        setting_key TEXT    NOT NULL,
                        value       INTEGER NOT NULL DEFAULT 1,
                        PRIMARY KEY (player_uuid, setting_key)
                    );
                """);
            }

            plugin.getLogger().info("SQLite database initialized successfully.");

        } catch (ClassNotFoundException e) {
            plugin.getLogger().severe("SQLite JDBC driver not found! Make sure the plugin is shaded correctly.");
            throw new RuntimeException(e);
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to initialize SQLite database!", e);
            throw new RuntimeException(e);
        }
    }

    @Override
    public void close() {
        try {
            if (connection != null && !connection.isClosed()) {
                connection.close();
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.WARNING, "Error closing database connection.", e);
        }
    }

    // -----------------------------------------------
    // Friend relationships
    // -----------------------------------------------

    @Override
    public CompletableFuture<Boolean> areFriends(UUID playerUUID, UUID friendUUID) {
        return CompletableFuture.supplyAsync(() -> {
            String sql = "SELECT 1 FROM friends WHERE player_uuid = ? AND friend_uuid = ? LIMIT 1;";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, playerUUID.toString());
                ps.setString(2, friendUUID.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next();
                }
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error checking friendship.", e);
                return false;
            }
        });
    }

    @Override
    public CompletableFuture<List<UUID>> getFriends(UUID playerUUID) {
        return CompletableFuture.supplyAsync(() -> {
            List<UUID> friends = new ArrayList<>();
            String sql = "SELECT friend_uuid FROM friends WHERE player_uuid = ?;";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, playerUUID.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        try {
                            friends.add(UUID.fromString(rs.getString("friend_uuid")));
                        } catch (IllegalArgumentException ignored) {
                            // Malformed UUID in database — skip it
                        }
                    }
                }
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error fetching friends list.", e);
            }
            return friends;
        });
    }

    @Override
    public CompletableFuture<Void> addFriend(UUID playerUUID, UUID friendUUID) {
        return CompletableFuture.runAsync(() -> {
            // Insert both directions for O(1) lookup in either direction
            String sql = "INSERT OR IGNORE INTO friends (player_uuid, friend_uuid) VALUES (?, ?);";
            try {
                connection.setAutoCommit(false);
                try (PreparedStatement ps = connection.prepareStatement(sql)) {
                    ps.setString(1, playerUUID.toString());
                    ps.setString(2, friendUUID.toString());
                    ps.executeUpdate();

                    ps.setString(1, friendUUID.toString());
                    ps.setString(2, playerUUID.toString());
                    ps.executeUpdate();
                }
                connection.commit();
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error adding friend.", e);
                try { connection.rollback(); } catch (SQLException ignored) {}
            } finally {
                try { connection.setAutoCommit(true); } catch (SQLException ignored) {}
            }
        });
    }

    @Override
    public CompletableFuture<Void> removeFriend(UUID playerUUID, UUID friendUUID) {
        return CompletableFuture.runAsync(() -> {
            String sql = "DELETE FROM friends WHERE (player_uuid = ? AND friend_uuid = ?) OR (player_uuid = ? AND friend_uuid = ?);";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, playerUUID.toString());
                ps.setString(2, friendUUID.toString());
                ps.setString(3, friendUUID.toString());
                ps.setString(4, playerUUID.toString());
                ps.executeUpdate();
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error removing friend.", e);
            }
        });
    }

    // -----------------------------------------------
    // Player settings
    // -----------------------------------------------

    @Override
    public CompletableFuture<Boolean> getSetting(UUID playerUUID, String key, boolean def) {
        return CompletableFuture.supplyAsync(() -> {
            String sql = "SELECT value FROM player_settings WHERE player_uuid = ? AND setting_key = ? LIMIT 1;";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, playerUUID.toString());
                ps.setString(2, key);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return rs.getInt("value") == 1;
                    }
                }
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error getting setting.", e);
            }
            return def;
        });
    }

    @Override
    public CompletableFuture<Void> setSetting(UUID playerUUID, String key, boolean value) {
        return CompletableFuture.runAsync(() -> {
            String sql = "INSERT INTO player_settings (player_uuid, setting_key, value) VALUES (?, ?, ?) " +
                         "ON CONFLICT(player_uuid, setting_key) DO UPDATE SET value = excluded.value;";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, playerUUID.toString());
                ps.setString(2, key);
                ps.setInt(3, value ? 1 : 0);
                ps.executeUpdate();
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error saving setting.", e);
            }
        });
    }

    @Override
    public CompletableFuture<Map<String, Boolean>> getAllSettings(UUID playerUUID) {
        return CompletableFuture.supplyAsync(() -> {
            Map<String, Boolean> settings = new HashMap<>();
            String sql = "SELECT setting_key, value FROM player_settings WHERE player_uuid = ?;";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, playerUUID.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        settings.put(rs.getString("setting_key"), rs.getInt("value") == 1);
                    }
                }
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error getting all settings.", e);
            }
            return settings;
        });
    }
}
