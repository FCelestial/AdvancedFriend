package top.miragedge.friends.storage;

import top.miragedge.friends.model.OfflineMessage;

import java.util.List;
import java.util.Map;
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
    CompletableFuture<Map<String, Boolean>> getAllSettings(UUID playerUUID);

    // -----------------------------------------------
    // Intimacy
    // -----------------------------------------------

    /**
     * Gets the intimacy value between two players.
     *
     * @param playerUUID UUID of the player
     * @param friendUUID UUID of the friend
     * @return CompletableFuture resolving to the intimacy value (0 if not set)
     */
    CompletableFuture<Integer> getIntimacy(UUID playerUUID, UUID friendUUID);

    /**
     * Gets all intimacy values for a player's friends in a single batch query.
     *
     * @param playerUUID UUID of the player
     * @return CompletableFuture resolving to a map of friend UUID → intimacy value
     */
    CompletableFuture<Map<UUID, Integer>> getIntimacies(UUID playerUUID);

    /**
     * Sets the intimacy value between two players.
     *
     * @param playerUUID UUID of the player
     * @param friendUUID UUID of the friend
     * @param value      the intimacy value to set
     * @return CompletableFuture that completes when the operation finishes
     */
    CompletableFuture<Void> setIntimacy(UUID playerUUID, UUID friendUUID, int value);

    /**
     * Atomically adds intimacy value between two players (SET intimacy = intimacy + ?).
     * This avoids the lost-update race condition of read-modify-write.
     *
     * @param playerUUID UUID of the player
     * @param friendUUID UUID of the friend
     * @param amount     the amount to add
     * @return CompletableFuture that completes when the operation finishes
     */
    CompletableFuture<Void> addIntimacyAtomic(UUID playerUUID, UUID friendUUID, int amount);

    /**
     * Gets the last interaction timestamp between two players.
     *
     * @param playerUUID UUID of the player
     * @param friendUUID UUID of the friend
     * @return CompletableFuture resolving to the last interaction timestamp (0 if never)
     */
    CompletableFuture<Long> getLastInteract(UUID playerUUID, UUID friendUUID);

    /**
     * Sets the last interaction timestamp between two players.
     *
     * @param playerUUID UUID of the player
     * @param friendUUID UUID of the friend
     * @param timestamp  the timestamp to set
     * @return CompletableFuture that completes when the operation finishes
     */
    CompletableFuture<Void> setLastInteract(UUID playerUUID, UUID friendUUID, long timestamp);

    // -----------------------------------------------
    // Birthday
    // -----------------------------------------------

    /**
     * Sets a player's birthday.
     *
     * @param playerUUID UUID of the player
     * @param birthDate  the birthday date string (MM-DD format)
     * @return CompletableFuture that completes when the operation finishes
     */
    CompletableFuture<Void> setBirthday(UUID playerUUID, String birthDate);

    /**
     * Gets a player's birthday.
     *
     * @param playerUUID UUID of the player
     * @return CompletableFuture resolving to the birthday date string, or null if not set
     */
    CompletableFuture<String> getBirthday(UUID playerUUID);

    /**
     * Removes a player's birthday.
     *
     * @param playerUUID UUID of the player
     * @return CompletableFuture that completes when the operation finishes
     */
    CompletableFuture<Void> removeBirthday(UUID playerUUID);

    /**
     * Gets all players whose birthday matches the given date.
     *
     * @param dateStr date string to match (MM-DD format)
     * @return CompletableFuture resolving to a list of player UUIDs
     */
    CompletableFuture<List<UUID>> getTodaysBirthdays(String dateStr);

    // -----------------------------------------------
    // Blacklist
    // -----------------------------------------------

    /**
     * Checks whether a player has blocked another.
     *
     * @param playerUUID UUID of the player who may have blocked
     * @param blockedUUID UUID of the potentially blocked player
     * @return CompletableFuture resolving to true if blocked
     */
    CompletableFuture<Boolean> isBlocked(UUID playerUUID, UUID blockedUUID);

    /**
     * Blocks a player.
     *
     * @param playerUUID UUID of the player doing the blocking
     * @param blockedUUID UUID of the player to block
     * @return CompletableFuture that completes when the operation finishes
     */
    CompletableFuture<Void> blockPlayer(UUID playerUUID, UUID blockedUUID);

    /**
     * Unblocks a player.
     *
     * @param playerUUID UUID of the player doing the unblocking
     * @param blockedUUID UUID of the player to unblock
     * @return CompletableFuture that completes when the operation finishes
     */
    CompletableFuture<Void> unblockPlayer(UUID playerUUID, UUID blockedUUID);

    /**
     * Gets the blacklist for a player.
     *
     * @param playerUUID UUID of the player
     * @return CompletableFuture resolving to a list of blocked player UUIDs
     */
    CompletableFuture<List<UUID>> getBlacklist(UUID playerUUID);

    // -----------------------------------------------
    // Friend Groups
    // -----------------------------------------------

    /**
     * Creates a new friend group.
     *
     * @param playerUUID UUID of the player
     * @param groupName  name of the group
     * @return CompletableFuture that completes when the operation finishes
     */
    CompletableFuture<Void> createGroup(UUID playerUUID, String groupName);

    /**
     * Deletes a friend group.
     *
     * @param playerUUID UUID of the player
     * @param groupName  name of the group to delete
     * @return CompletableFuture that completes when the operation finishes
     */
    CompletableFuture<Void> deleteGroup(UUID playerUUID, String groupName);

    /**
     * Sets the group for a friend relationship.
     *
     * @param playerUUID UUID of the player
     * @param friendUUID UUID of the friend
     * @param groupName  name of the group
     * @return CompletableFuture that completes when the operation finishes
     */
    CompletableFuture<Void> setFriendGroup(UUID playerUUID, UUID friendUUID, String groupName);

    /**
     * Gets the group name for a friend relationship.
     *
     * @param playerUUID UUID of the player
     * @param friendUUID UUID of the friend
     * @return CompletableFuture resolving to the group name, or null if not set
     */
    CompletableFuture<String> getFriendGroup(UUID playerUUID, UUID friendUUID);

    /**
     * Gets all groups for a player.
     *
     * @param playerUUID UUID of the player
     * @return CompletableFuture resolving to a list of group names
     */
    CompletableFuture<List<String>> getGroups(UUID playerUUID);

    /**
     * Gets all members of a specific group.
     *
     * @param playerUUID UUID of the player
     * @param groupName  name of the group
     * @return CompletableFuture resolving to a list of friend UUIDs in the group
     */
    CompletableFuture<List<UUID>> getGroupMembers(UUID playerUUID, String groupName);

    // -----------------------------------------------
    // Notes
    // -----------------------------------------------

    /**
     * Sets a note for a friend relationship.
     *
     * @param playerUUID UUID of the player
     * @param friendUUID UUID of the friend
     * @param note       the note text
     * @return CompletableFuture that completes when the operation finishes
     */
    CompletableFuture<Void> setNote(UUID playerUUID, UUID friendUUID, String note);

    /**
     * Gets the note for a friend relationship.
     *
     * @param playerUUID UUID of the player
     * @param friendUUID UUID of the friend
     * @return CompletableFuture resolving to the note text, or empty string if not set
     */
    CompletableFuture<String> getNote(UUID playerUUID, UUID friendUUID);

    /**
     * Removes the note for a friend relationship.
     *
     * @param playerUUID UUID of the player
     * @param friendUUID UUID of the friend
     * @return CompletableFuture that completes when the operation finishes
     */
    CompletableFuture<Void> removeNote(UUID playerUUID, UUID friendUUID);

        // -----------------------------------------------
            // Friend-since (for anniversary)
            // -----------------------------------------------

            /**
             * Gets the timestamp when two players became friends.
             *
             * @param playerUUID UUID of the player
             * @param friendUUID UUID of the friend
             * @return CompletableFuture resolving to the epoch millis timestamp, or 0 if unknown
             */
            CompletableFuture<Long> getFriendSince(UUID playerUUID, UUID friendUUID);

            // -----------------------------------------------
            // Offline messages
            // -----------------------------------------------

        /**
         * Saves an offline message from one player to another.
         *
         * @param from    UUID of the sender
         * @param to      UUID of the recipient
         * @param message the message content
         * @return CompletableFuture that completes when the operation finishes
         */
        CompletableFuture<Void> saveOfflineMessage(UUID from, UUID to, String message);

        /**
         * Retrieves all offline messages for a given player, ordered by sent_at ascending.
         *
         * @param to UUID of the recipient
         * @return CompletableFuture resolving to a list of OfflineMessage objects
         */
        CompletableFuture<List<OfflineMessage>> getOfflineMessages(UUID to);

        /**
         * Marks a single offline message as read.
         *
         * @param messageId the message ID
         * @return CompletableFuture that completes when the operation finishes
         */
        CompletableFuture<Void> markMessageRead(long messageId);

        /**
         * Deletes a single offline message by its ID.
         *
         * @param messageId the message ID
         * @return CompletableFuture that completes when the operation finishes
         */
        CompletableFuture<Void> deleteMessage(long messageId);

        /**
         * Gets the count of unread offline messages for a player.
         *
         * @param to UUID of the recipient
         * @return CompletableFuture resolving to the unread count
         */
        CompletableFuture<Integer> getUnreadCount(UUID to);
    }