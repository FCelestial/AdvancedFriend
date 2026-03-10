package me.execute.advancedfriends.storage;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Abstraction layer for database operations.
 * All mutating operations are performed asynchronously.
 */
public interface Database {

    /**
     * Sets up the database schema (tables, indexes, etc.).
     */
    void initialize();

    /**
     * Closes the database connection cleanly.
     */
    void close();

    // -----------------------------------------------
    // Friend relationships
    // -----------------------------------------------

    /**
     * Checks whether two players are friends.
     *
     * @param playerUUID UUID of the first player
     * @param friendUUID UUID of the second player
     * @return CompletableFuture resolving to true if they are friends
     */
    CompletableFuture<Boolean> areFriends(UUID playerUUID, UUID friendUUID);

    /**
     * Retrieves all friend UUIDs for a given player.
     *
     * @param playerUUID player's UUID
     * @return CompletableFuture resolving to a list of friend UUIDs
     */
    CompletableFuture<List<UUID>> getFriends(UUID playerUUID);

    /**
     * Adds a mutual friendship between two players.
     *
     * @param playerUUID UUID of player one
     * @param friendUUID UUID of player two
     * @return CompletableFuture that completes when the operation finishes
     */
    CompletableFuture<Void> addFriend(UUID playerUUID, UUID friendUUID);

    /**
     * Removes a mutual friendship between two players.
     *
     * @param playerUUID UUID of player one
     * @param friendUUID UUID of player two
     * @return CompletableFuture that completes when the operation finishes
     */
    CompletableFuture<Void> removeFriend(UUID playerUUID, UUID friendUUID);

    // -----------------------------------------------
    // Player settings
    // -----------------------------------------------

    /**
     * Loads a player's settings value for a given key.
     *
     * @param playerUUID player's UUID
     * @param key        the setting key
     * @param def        default value if not set
     * @return CompletableFuture resolving to the boolean value
     */
    CompletableFuture<Boolean> getSetting(UUID playerUUID, String key, boolean def);

    /**
     * Saves a player's setting.
     *
     * @param playerUUID player's UUID
     * @param key        the setting key
     * @param value      the value to store
     * @return CompletableFuture that completes when the operation finishes
     */
    CompletableFuture<Void> setSetting(UUID playerUUID, String key, boolean value);

    /**
     * Loads all settings for a player as a map.
     * Key: setting name, Value: boolean value.
     *
     * @param playerUUID player's UUID
     * @return CompletableFuture resolving to a map of settings
     */
    CompletableFuture<java.util.Map<String, Boolean>> getAllSettings(UUID playerUUID);
}
