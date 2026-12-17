package top.miragedge.friends.managers;

import top.miragedge.friends.MiragEdgeFriends;
import top.miragedge.friends.storage.Database;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages per-player settings (toggles).
 * Caches values in memory; persists to database asynchronously.
 *
 * Supported keys:
 *   requests    — whether the player accepts friend requests
 *   joinmessages — whether the player sees friend join notifications
 *   party       — whether the player accepts party invites from friends
 */
public class SettingsManager {

    public static final String KEY_REQUESTS     = "requests";
    public static final String KEY_JOIN_MESSAGES = "joinmessages";
    public static final String KEY_PARTY        = "party";

    private final MiragEdgeFriends plugin;
    private final Database database;

    /** Cache: playerUUID → setting key → value */
    private final Map<UUID, Map<String, Boolean>> cache = new ConcurrentHashMap<>();

    public SettingsManager(MiragEdgeFriends plugin) {
        this.plugin = plugin;
        this.database = plugin.getDatabase();
    }

    // -----------------------------------------------
    // Cache lifecycle
    // -----------------------------------------------

    /**
     * Loads all settings for a player into the cache.
     *
     * @param playerUUID player's UUID
     * @return CompletableFuture that completes when loading is done
     */
    public CompletableFuture<Void> loadPlayer(UUID playerUUID) {
        return database.getAllSettings(playerUUID).thenAccept(settings ->
            cache.put(playerUUID, new ConcurrentHashMap<>(settings))
        );
    }

    /**
     * Removes a player's settings from the in-memory cache.
     *
     * @param playerUUID player's UUID
     */
    public void unloadPlayer(UUID playerUUID) {
        cache.remove(playerUUID);
    }

    // -----------------------------------------------
    // Read
    // -----------------------------------------------

    /**
     * Gets a setting value, using cache when available.
     * Defaults to true (all features enabled by default).
     *
     * @param playerUUID player's UUID
     * @param key        setting key
     * @return true if the feature is enabled
     */
    public boolean getSetting(UUID playerUUID, String key) {
        Map<String, Boolean> playerCache = cache.get(playerUUID);
        if (playerCache != null) {
            return playerCache.getOrDefault(key, true);
        }
        // Player not cached — safe default (enabled)
        return true;
    }

    // -----------------------------------------------
    // Write
    // -----------------------------------------------

    /**
     * Toggles a setting and persists it asynchronously.
     *
     * @param playerUUID player's UUID
     * @param key        setting key
     * @return the new value after toggling
     */
    public boolean toggleSetting(UUID playerUUID, String key) {
        boolean current = getSetting(playerUUID, key);
        boolean newValue = !current;

        // Update cache
        cache.computeIfAbsent(playerUUID, k -> new ConcurrentHashMap<>()).put(key, newValue);

        // Persist
        database.setSetting(playerUUID, key, newValue);

        return newValue;
    }

    /**
     * Sets a setting directly.
     *
     * @param playerUUID player's UUID
     * @param key        setting key
     * @param value      new value
     */
    public CompletableFuture<Void> setSetting(UUID playerUUID, String key, boolean value) {
            cache.computeIfAbsent(playerUUID, k -> new ConcurrentHashMap<>()).put(key, value);
            return database.setSetting(playerUUID, key, value);
        }

    // -----------------------------------------------
    // Convenience checkers
    // -----------------------------------------------

    public boolean acceptsRequests(UUID playerUUID) {
        return getSetting(playerUUID, KEY_REQUESTS);
    }

    public boolean seesJoinMessages(UUID playerUUID) {
        return getSetting(playerUUID, KEY_JOIN_MESSAGES);
    }

    public boolean acceptsParty(UUID playerUUID) {
        return getSetting(playerUUID, KEY_PARTY);
    }

    /**
     * Called on plugin reload — clears cached config values.
     * Player caches (from database) are NOT cleared.
     */
    public void reload() {
        // Settings are database-backed, nothing config-dependent to clear here.
    }
}
