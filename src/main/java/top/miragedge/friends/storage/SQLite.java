package top.miragedge.friends.storage;

import top.miragedge.friends.MiragEdgeFriends;
import top.miragedge.friends.model.OfflineMessage;
import org.bukkit.Bukkit;

import java.io.File;
import java.sql.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;

/**
 * SQLite implementation of the Database interface.
 * Uses WAL journal mode for improved concurrent read performance.
 * All write operations are asynchronous (off the main thread).
 */
public class SQLite implements Database {

    private final MiragEdgeFriends plugin;
    private Connection connection;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public SQLite(MiragEdgeFriends plugin) {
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
            // Load the SQLite JDBC driver
            Class.forName("org.sqlite.JDBC");
            connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile.getAbsolutePath());

            try (Statement stmt = connection.createStatement()) {
                // Enable WAL mode for better concurrency
                stmt.execute("PRAGMA journal_mode=WAL;");
                stmt.execute("PRAGMA foreign_keys=ON;");
                stmt.execute("PRAGMA busy_timeout=5000;");

                // Friends table — stores directional pairs; we insert both directions
                stmt.execute("""
                    CREATE TABLE IF NOT EXISTS friends (
                        player_uuid   TEXT    NOT NULL,
                        friend_uuid   TEXT    NOT NULL,
                        since         INTEGER NOT NULL DEFAULT (strftime('%s','now')),
                        intimacy      INTEGER NOT NULL DEFAULT 0,
                        last_interact INTEGER NOT NULL DEFAULT 0,
                        note          TEXT    NOT NULL DEFAULT '',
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

                // Birthdays table
                stmt.execute("""
                    CREATE TABLE IF NOT EXISTS birthdays (
                        player_uuid TEXT    NOT NULL PRIMARY KEY,
                        birth_date  TEXT    NOT NULL,
                        birth_year  INTEGER NOT NULL DEFAULT 0,
                        created_at  INTEGER NOT NULL DEFAULT (strftime('%s','now'))
                    );
                """);

                // Blacklist table
                stmt.execute("""
                    CREATE TABLE IF NOT EXISTS blacklist (
                        player_uuid  TEXT    NOT NULL,
                        blocked_uuid TEXT    NOT NULL,
                        reason       TEXT    NOT NULL DEFAULT '',
                        created_at   INTEGER NOT NULL DEFAULT (strftime('%s','now')),
                        PRIMARY KEY (player_uuid, blocked_uuid)
                    );
                """);

                // Index for blacklist lookups
                stmt.execute("""
                    CREATE INDEX IF NOT EXISTS idx_blacklist_player
                        ON blacklist (player_uuid);
                """);

                // Friend groups table
                stmt.execute("""
                    CREATE TABLE IF NOT EXISTS friend_groups (
                        player_uuid  TEXT    NOT NULL,
                        group_name   TEXT    NOT NULL,
                        icon_material TEXT   NOT NULL DEFAULT 'WHITE_WOOL',
                        sort_order   INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY (player_uuid, group_name)
                    );
                """);

                // Friend group members table
                stmt.execute("""
                    CREATE TABLE IF NOT EXISTS friend_group_members (
                        player_uuid TEXT NOT NULL,
                        friend_uuid TEXT NOT NULL,
                        group_name  TEXT NOT NULL DEFAULT '朋友',
                        PRIMARY KEY (player_uuid, friend_uuid)
                    );
                """);

                // Index for group member lookups
                                stmt.execute("""
                                    CREATE INDEX IF NOT EXISTS idx_fgm_player
                                        ON friend_group_members (player_uuid);
                                """);

                                // Offline messages table
                                stmt.execute("""
                                    CREATE TABLE IF NOT EXISTS offline_messages (
                                        id          INTEGER PRIMARY KEY AUTOINCREMENT,
                                        from_uuid   TEXT    NOT NULL,
                                        to_uuid     TEXT    NOT NULL,
                                        message     TEXT    NOT NULL,
                                        sent_at     BIGINT  NOT NULL,
                                        read        INTEGER NOT NULL DEFAULT 0
                                    );
                                """);

                                // Index for offline message recipient lookups
                                stmt.execute("""
                                    CREATE INDEX IF NOT EXISTS idx_msg_to
                                        ON offline_messages (to_uuid);
                                """);

                                // Migration: add columns to existing friends table if they don't exist
                                migrateFriendsTable();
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

    /**
     * Migrates the friends table by adding new columns if they don't already exist.
     * This allows upgrades from older versions of the plugin.
     */
    private void migrateFriendsTable() {
        try (Statement stmt = connection.createStatement()) {
            // Check which columns exist by querying PRAGMA table_info
            Set<String> existingColumns = new HashSet<>();
            try (ResultSet rs = stmt.executeQuery("PRAGMA table_info(friends);")) {
                while (rs.next()) {
                    existingColumns.add(rs.getString("name"));
                }
            }

            // Add missing columns
            if (!existingColumns.contains("intimacy")) {
                stmt.execute("ALTER TABLE friends ADD COLUMN intimacy INTEGER NOT NULL DEFAULT 0;");
            }
            if (!existingColumns.contains("last_interact")) {
                stmt.execute("ALTER TABLE friends ADD COLUMN last_interact INTEGER NOT NULL DEFAULT 0;");
            }
            if (!existingColumns.contains("note")) {
                stmt.execute("ALTER TABLE friends ADD COLUMN note TEXT NOT NULL DEFAULT '';");
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.WARNING, "Error migrating friends table.", e);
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
        } finally {
            executor.shutdown();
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
        }, executor);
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
        }, executor);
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
        }, executor);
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

            // Also clean up group membership
            String cleanupSql = "DELETE FROM friend_group_members WHERE (player_uuid = ? AND friend_uuid = ?) OR (player_uuid = ? AND friend_uuid = ?);";
            try (PreparedStatement ps = connection.prepareStatement(cleanupSql)) {
                ps.setString(1, playerUUID.toString());
                ps.setString(2, friendUUID.toString());
                ps.setString(3, friendUUID.toString());
                ps.setString(4, playerUUID.toString());
                ps.executeUpdate();
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error cleaning up group memberships on friend removal.", e);
            }
        }, executor);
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
        }, executor);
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
        }, executor);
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
        }, executor);
    }

    // -----------------------------------------------
    // Intimacy
    // -----------------------------------------------

    @Override
    public CompletableFuture<Integer> getIntimacy(UUID playerUUID, UUID friendUUID) {
        return CompletableFuture.supplyAsync(() -> {
            String sql = "SELECT intimacy FROM friends WHERE player_uuid = ? AND friend_uuid = ? LIMIT 1;";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, playerUUID.toString());
                ps.setString(2, friendUUID.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return rs.getInt("intimacy");
                    }
                }
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error getting intimacy.", e);
            }
            return 0;
        }, executor);
    }

    @Override
    public CompletableFuture<Map<UUID, Integer>> getIntimacies(UUID playerUUID) {
        return CompletableFuture.supplyAsync(() -> {
            Map<UUID, Integer> result = new HashMap<>();
            String sql = "SELECT friend_uuid, intimacy FROM friends WHERE player_uuid = ?;";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, playerUUID.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        try {
                            result.put(UUID.fromString(rs.getString("friend_uuid")),
                                       rs.getInt("intimacy"));
                        } catch (IllegalArgumentException ignored) {
                            // Malformed UUID in database — skip it
                        }
                    }
                }
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error getting all intimacies.", e);
            }
            return result;
        }, executor);
    }

    @Override
    public CompletableFuture<Void> setIntimacy(UUID playerUUID, UUID friendUUID, int value) {
        return CompletableFuture.runAsync(() -> {
            String sql = "UPDATE friends SET intimacy = ? WHERE player_uuid = ? AND friend_uuid = ?;";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setInt(1, value);
                ps.setString(2, playerUUID.toString());
                ps.setString(3, friendUUID.toString());
                ps.executeUpdate();
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error setting intimacy.", e);
            }
        }, executor);
    }

    @Override
    public CompletableFuture<Void> addIntimacyAtomic(UUID playerUUID, UUID friendUUID, int amount) {
        return CompletableFuture.runAsync(() -> {
            String sql = "UPDATE friends SET intimacy = intimacy + ? WHERE player_uuid = ? AND friend_uuid = ?;";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setInt(1, amount);
                ps.setString(2, playerUUID.toString());
                ps.setString(3, friendUUID.toString());
                ps.executeUpdate();
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error adding intimacy.", e);
            }
        }, executor);
    }

    @Override
    public CompletableFuture<Long> getLastInteract(UUID playerUUID, UUID friendUUID) {
        return CompletableFuture.supplyAsync(() -> {
            String sql = "SELECT last_interact FROM friends WHERE player_uuid = ? AND friend_uuid = ? LIMIT 1;";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, playerUUID.toString());
                ps.setString(2, friendUUID.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return rs.getLong("last_interact");
                    }
                }
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error getting last interact.", e);
            }
            return 0L;
        }, executor);
    }

    @Override
    public CompletableFuture<Void> setLastInteract(UUID playerUUID, UUID friendUUID, long timestamp) {
        return CompletableFuture.runAsync(() -> {
            String sql = "UPDATE friends SET last_interact = ? WHERE player_uuid = ? AND friend_uuid = ?;";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setLong(1, timestamp);
                ps.setString(2, playerUUID.toString());
                ps.setString(3, friendUUID.toString());
                ps.executeUpdate();
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error setting last interact.", e);
            }
        }, executor);
    }

    // -----------------------------------------------
    // Birthday
    // -----------------------------------------------

    @Override
    public CompletableFuture<Void> setBirthday(UUID playerUUID, String birthDate) {
        return CompletableFuture.runAsync(() -> {
            String sql = "INSERT INTO birthdays (player_uuid, birth_date, birth_year) VALUES (?, ?, ?) " +
                         "ON CONFLICT(player_uuid) DO UPDATE SET birth_date = excluded.birth_date, birth_year = excluded.birth_year;";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, playerUUID.toString());
                ps.setString(2, birthDate);
                // Parse year from birthDate if it's a full date (YYYY-MM-DD), otherwise store 0
                int year = 0;
                if (birthDate != null && birthDate.length() > 5) {
                    try {
                        year = Integer.parseInt(birthDate.substring(0, 4));
                    } catch (NumberFormatException ignored) {}
                }
                ps.setInt(3, year);
                ps.executeUpdate();
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error setting birthday.", e);
            }
        }, executor);
    }

    @Override
    public CompletableFuture<String> getBirthday(UUID playerUUID) {
        return CompletableFuture.supplyAsync(() -> {
            String sql = "SELECT birth_date FROM birthdays WHERE player_uuid = ? LIMIT 1;";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, playerUUID.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return rs.getString("birth_date");
                    }
                }
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error getting birthday.", e);
            }
            return null;
        }, executor);
    }

    @Override
    public CompletableFuture<Void> removeBirthday(UUID playerUUID) {
        return CompletableFuture.runAsync(() -> {
            String sql = "DELETE FROM birthdays WHERE player_uuid = ?;";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, playerUUID.toString());
                ps.executeUpdate();
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error removing birthday.", e);
            }
        }, executor);
    }

    @Override
    public CompletableFuture<List<UUID>> getTodaysBirthdays(String dateStr) {
        return CompletableFuture.supplyAsync(() -> {
            List<UUID> players = new ArrayList<>();
            // Support both MM-DD and full date matching
            String sql = "SELECT player_uuid FROM birthdays WHERE birth_date LIKE ?;";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, "%" + dateStr);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        try {
                            players.add(UUID.fromString(rs.getString("player_uuid")));
                        } catch (IllegalArgumentException ignored) {}
                    }
                }
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error getting today's birthdays.", e);
            }
            return players;
        }, executor);
    }

    // -----------------------------------------------
    // Blacklist
    // -----------------------------------------------

    @Override
    public CompletableFuture<Boolean> isBlocked(UUID playerUUID, UUID blockedUUID) {
        return CompletableFuture.supplyAsync(() -> {
            String sql = "SELECT 1 FROM blacklist WHERE player_uuid = ? AND blocked_uuid = ? LIMIT 1;";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, playerUUID.toString());
                ps.setString(2, blockedUUID.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next();
                }
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error checking blacklist.", e);
                return false;
            }
        }, executor);
    }

    @Override
    public CompletableFuture<Void> blockPlayer(UUID playerUUID, UUID blockedUUID) {
        return CompletableFuture.runAsync(() -> {
            String sql = "INSERT OR IGNORE INTO blacklist (player_uuid, blocked_uuid) VALUES (?, ?);";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, playerUUID.toString());
                ps.setString(2, blockedUUID.toString());
                ps.executeUpdate();
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error blocking player.", e);
            }
        }, executor);
    }

    @Override
    public CompletableFuture<Void> unblockPlayer(UUID playerUUID, UUID blockedUUID) {
        return CompletableFuture.runAsync(() -> {
            String sql = "DELETE FROM blacklist WHERE player_uuid = ? AND blocked_uuid = ?;";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, playerUUID.toString());
                ps.setString(2, blockedUUID.toString());
                ps.executeUpdate();
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error unblocking player.", e);
            }
        }, executor);
    }

    @Override
    public CompletableFuture<List<UUID>> getBlacklist(UUID playerUUID) {
        return CompletableFuture.supplyAsync(() -> {
            List<UUID> blocked = new ArrayList<>();
            String sql = "SELECT blocked_uuid FROM blacklist WHERE player_uuid = ?;";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, playerUUID.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        try {
                            blocked.add(UUID.fromString(rs.getString("blocked_uuid")));
                        } catch (IllegalArgumentException ignored) {}
                    }
                }
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error getting blacklist.", e);
            }
            return blocked;
        }, executor);
    }

    // -----------------------------------------------
    // Friend Groups
    // -----------------------------------------------

    @Override
    public CompletableFuture<Void> createGroup(UUID playerUUID, String groupName) {
        return CompletableFuture.runAsync(() -> {
            String sql = "INSERT OR IGNORE INTO friend_groups (player_uuid, group_name) VALUES (?, ?);";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, playerUUID.toString());
                ps.setString(2, groupName);
                ps.executeUpdate();
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error creating group.", e);
            }
        }, executor);
    }

    @Override
    public CompletableFuture<Void> deleteGroup(UUID playerUUID, String groupName) {
        return CompletableFuture.runAsync(() -> {
            try {
                connection.setAutoCommit(false);

                // Delete the group
                String deleteGroupSql = "DELETE FROM friend_groups WHERE player_uuid = ? AND group_name = ?;";
                try (PreparedStatement ps = connection.prepareStatement(deleteGroupSql)) {
                    ps.setString(1, playerUUID.toString());
                    ps.setString(2, groupName);
                    ps.executeUpdate();
                }

                // Reset members of that group to '朋友' default
                String resetMembersSql = "UPDATE friend_group_members SET group_name = '朋友' WHERE player_uuid = ? AND group_name = ?;";
                try (PreparedStatement ps = connection.prepareStatement(resetMembersSql)) {
                    ps.setString(1, playerUUID.toString());
                    ps.setString(2, groupName);
                    ps.executeUpdate();
                }

                connection.commit();
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error deleting group.", e);
                try { connection.rollback(); } catch (SQLException ignored) {}
            } finally {
                try { connection.setAutoCommit(true); } catch (SQLException ignored) {}
            }
        }, executor);
    }

    @Override
    public CompletableFuture<Void> setFriendGroup(UUID playerUUID, UUID friendUUID, String groupName) {
        return CompletableFuture.runAsync(() -> {
            String sql = "INSERT INTO friend_group_members (player_uuid, friend_uuid, group_name) VALUES (?, ?, ?) " +
                         "ON CONFLICT(player_uuid, friend_uuid) DO UPDATE SET group_name = excluded.group_name;";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, playerUUID.toString());
                ps.setString(2, friendUUID.toString());
                ps.setString(3, groupName);
                ps.executeUpdate();
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error setting friend group.", e);
            }
        }, executor);
    }

    @Override
    public CompletableFuture<String> getFriendGroup(UUID playerUUID, UUID friendUUID) {
        return CompletableFuture.supplyAsync(() -> {
            String sql = "SELECT group_name FROM friend_group_members WHERE player_uuid = ? AND friend_uuid = ? LIMIT 1;";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, playerUUID.toString());
                ps.setString(2, friendUUID.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return rs.getString("group_name");
                    }
                }
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error getting friend group.", e);
            }
            return null;
        }, executor);
    }

    @Override
    public CompletableFuture<List<String>> getGroups(UUID playerUUID) {
        return CompletableFuture.supplyAsync(() -> {
            List<String> groups = new ArrayList<>();
            String sql = "SELECT group_name FROM friend_groups WHERE player_uuid = ? ORDER BY sort_order ASC;";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, playerUUID.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        groups.add(rs.getString("group_name"));
                    }
                }
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error getting groups.", e);
            }
            return groups;
        }, executor);
    }

    @Override
    public CompletableFuture<List<UUID>> getGroupMembers(UUID playerUUID, String groupName) {
        return CompletableFuture.supplyAsync(() -> {
            List<UUID> members = new ArrayList<>();
            String sql = "SELECT friend_uuid FROM friend_group_members WHERE player_uuid = ? AND group_name = ?;";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, playerUUID.toString());
                ps.setString(2, groupName);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        try {
                            members.add(UUID.fromString(rs.getString("friend_uuid")));
                        } catch (IllegalArgumentException ignored) {}
                    }
                }
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error getting group members.", e);
            }
            return members;
        }, executor);
    }

    // -----------------------------------------------
    // Notes
    // -----------------------------------------------

    @Override
    public CompletableFuture<Void> setNote(UUID playerUUID, UUID friendUUID, String note) {
        return CompletableFuture.runAsync(() -> {
            String sql = "UPDATE friends SET note = ? WHERE player_uuid = ? AND friend_uuid = ?;";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, note);
                ps.setString(2, playerUUID.toString());
                ps.setString(3, friendUUID.toString());
                ps.executeUpdate();
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error setting note.", e);
            }
        }, executor);
    }

    @Override
    public CompletableFuture<String> getNote(UUID playerUUID, UUID friendUUID) {
        return CompletableFuture.supplyAsync(() -> {
            String sql = "SELECT note FROM friends WHERE player_uuid = ? AND friend_uuid = ? LIMIT 1;";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, playerUUID.toString());
                ps.setString(2, friendUUID.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return rs.getString("note");
                    }
                }
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Error getting note.", e);
            }
            return "";
        }, executor);
    }

    @Override
        public CompletableFuture<Void> removeNote(UUID playerUUID, UUID friendUUID) {
            return CompletableFuture.runAsync(() -> {
                String sql = "UPDATE friends SET note = '' WHERE player_uuid = ? AND friend_uuid = ?;";
                try (PreparedStatement ps = connection.prepareStatement(sql)) {
                    ps.setString(1, playerUUID.toString());
                    ps.setString(2, friendUUID.toString());
                    ps.executeUpdate();
                } catch (SQLException e) {
                    plugin.getLogger().log(Level.WARNING, "Error removing note.", e);
                }
            }, executor);
        }

        // -----------------------------------------------
                // Friend-since (for anniversary)
                // -----------------------------------------------

                @Override
                public CompletableFuture<Long> getFriendSince(UUID playerUUID, UUID friendUUID) {
                    return CompletableFuture.supplyAsync(() -> {
                        String sql = "SELECT since FROM friends WHERE player_uuid = ? AND friend_uuid = ? LIMIT 1;";
                        try (PreparedStatement ps = connection.prepareStatement(sql)) {
                            ps.setString(1, playerUUID.toString());
                            ps.setString(2, friendUUID.toString());
                            try (ResultSet rs = ps.executeQuery()) {
                                if (rs.next()) {
                                    return rs.getLong("since") * 1000L; // stored as epoch seconds
                                }
                            }
                        } catch (SQLException e) {
                            plugin.getLogger().log(Level.WARNING, "Error getting friend-since timestamp.", e);
                        }
                        return 0L;
                    }, executor);
                }

                // -----------------------------------------------
                // Offline messages
                // -----------------------------------------------

        @Override
        public CompletableFuture<Void> saveOfflineMessage(UUID from, UUID to, String message) {
            return CompletableFuture.runAsync(() -> {
                String sql = "INSERT INTO offline_messages (from_uuid, to_uuid, message, sent_at) VALUES (?, ?, ?, ?);";
                try (PreparedStatement ps = connection.prepareStatement(sql)) {
                    ps.setString(1, from.toString());
                    ps.setString(2, to.toString());
                    ps.setString(3, message);
                    ps.setLong(4, System.currentTimeMillis());
                    ps.executeUpdate();
                } catch (SQLException e) {
                    plugin.getLogger().log(Level.WARNING, "Error saving offline message.", e);
                }
            }, executor);
        }

        @Override
        public CompletableFuture<List<OfflineMessage>> getOfflineMessages(UUID to) {
            return CompletableFuture.supplyAsync(() -> {
                List<OfflineMessage> messages = new ArrayList<>();
                String sql = "SELECT id, from_uuid, to_uuid, message, sent_at, read FROM offline_messages WHERE to_uuid = ? ORDER BY sent_at ASC;";
                try (PreparedStatement ps = connection.prepareStatement(sql)) {
                    ps.setString(1, to.toString());
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            messages.add(new OfflineMessage(
                                rs.getLong("id"),
                                UUID.fromString(rs.getString("from_uuid")),
                                UUID.fromString(rs.getString("to_uuid")),
                                rs.getString("message"),
                                rs.getLong("sent_at"),
                                rs.getInt("read") == 1
                            ));
                        }
                    }
                } catch (SQLException e) {
                    plugin.getLogger().log(Level.WARNING, "Error getting offline messages.", e);
                }
                return messages;
            }, executor);
        }

        @Override
        public CompletableFuture<Void> markMessageRead(long messageId) {
            return CompletableFuture.runAsync(() -> {
                String sql = "UPDATE offline_messages SET read = 1 WHERE id = ?;";
                try (PreparedStatement ps = connection.prepareStatement(sql)) {
                    ps.setLong(1, messageId);
                    ps.executeUpdate();
                } catch (SQLException e) {
                    plugin.getLogger().log(Level.WARNING, "Error marking message as read.", e);
                }
            }, executor);
        }

        @Override
        public CompletableFuture<Void> deleteMessage(long messageId) {
            return CompletableFuture.runAsync(() -> {
                String sql = "DELETE FROM offline_messages WHERE id = ?;";
                try (PreparedStatement ps = connection.prepareStatement(sql)) {
                    ps.setLong(1, messageId);
                    ps.executeUpdate();
                } catch (SQLException e) {
                    plugin.getLogger().log(Level.WARNING, "Error deleting offline message.", e);
                }
            }, executor);
        }

        @Override
        public CompletableFuture<Integer> getUnreadCount(UUID to) {
            return CompletableFuture.supplyAsync(() -> {
                String sql = "SELECT COUNT(*) FROM offline_messages WHERE to_uuid = ? AND read = 0;";
                try (PreparedStatement ps = connection.prepareStatement(sql)) {
                    ps.setString(1, to.toString());
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            return rs.getInt(1);
                        }
                    }
                } catch (SQLException e) {
                    plugin.getLogger().log(Level.WARNING, "Error getting unread count.", e);
                }
                return 0;
            }, executor);
        }
    }