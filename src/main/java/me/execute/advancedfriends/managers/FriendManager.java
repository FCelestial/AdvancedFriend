package me.execute.advancedfriends.managers;

import me.execute.advancedfriends.AdvancedFriends;
import me.execute.advancedfriends.storage.Database;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages friend relationships.
 * Caches friend lists in memory for fast GUI lookups;
 * all persistent operations go through the Database layer.
 */
public class FriendManager {

    private final AdvancedFriends plugin;
    private final Database database;

    /**
     * In-memory cache: playerUUID → set of friend UUIDs.
     * Populated lazily on first access and kept up-to-date on mutations.
     */
    private final Map<UUID, Set<UUID>> friendCache = new ConcurrentHashMap<>();

    public FriendManager(AdvancedFriends plugin, Database database) {
        this.plugin = plugin;
        this.database = database;
    }

    // -----------------------------------------------
    // Cache management
    // -----------------------------------------------

    /**
     * Loads a player's friend list into the cache asynchronously.
     * Should be called when a player joins.
     *
     * @param playerUUID player's UUID
     */
    public CompletableFuture<Void> loadPlayer(UUID playerUUID) {
        return database.getFriends(playerUUID).thenAccept(friends ->
            friendCache.put(playerUUID, new HashSet<>(friends))
        );
    }

    /**
     * Evicts a player's data from the in-memory cache.
     * Should be called when a player quits.
     *
     * @param playerUUID player's UUID
     */
    public void unloadPlayer(UUID playerUUID) {
        friendCache.remove(playerUUID);
    }

    // -----------------------------------------------
    // Read operations (cache-first)
    // -----------------------------------------------

    /**
     * Returns cached friend UUIDs for an online player.
     * Falls back to a database query if the player is not cached
     * (e.g. offline player lookup).
     *
     * @param playerUUID player's UUID
     * @return CompletableFuture resolving to an unmodifiable set of friend UUIDs
     */
    public CompletableFuture<Set<UUID>> getFriends(UUID playerUUID) {
        if (friendCache.containsKey(playerUUID)) {
            return CompletableFuture.completedFuture(
                Collections.unmodifiableSet(friendCache.get(playerUUID))
            );
        }
        return database.getFriends(playerUUID).thenApply(list -> {
            Set<UUID> set = new HashSet<>(list);
            friendCache.put(playerUUID, set);
            return Collections.unmodifiableSet(set);
        });
    }

    /**
     * Returns the number of friends a player has.
     *
     * @param playerUUID player's UUID
     * @return CompletableFuture resolving to friend count
     */
    public CompletableFuture<Integer> getFriendCount(UUID playerUUID) {
        return getFriends(playerUUID).thenApply(Set::size);
    }

    /**
     * Counts how many friends are currently online.
     *
     * @param playerUUID player's UUID
     * @return CompletableFuture resolving to online friend count
     */
    public CompletableFuture<Integer> getOnlineFriendCount(UUID playerUUID) {
        return getFriends(playerUUID).thenApply(friends ->
            (int) friends.stream()
                .filter(uuid -> Bukkit.getPlayer(uuid) != null)
                .count()
        );
    }

    /**
     * Checks whether two players are friends using the cache.
     *
     * @param playerUUID UUID of the first player
     * @param friendUUID UUID of the second player
     * @return CompletableFuture resolving to true if they are friends
     */
    public CompletableFuture<Boolean> areFriends(UUID playerUUID, UUID friendUUID) {
        if (friendCache.containsKey(playerUUID)) {
            return CompletableFuture.completedFuture(
                friendCache.get(playerUUID).contains(friendUUID)
            );
        }
        return database.areFriends(playerUUID, friendUUID);
    }

    // -----------------------------------------------
    // Write operations
    // -----------------------------------------------

    /**
     * Adds a mutual friendship, updating both cache and database.
     *
     * @param playerUUID UUID of player one
     * @param friendUUID UUID of player two
     * @return CompletableFuture that completes when the operation finishes
     */
    public CompletableFuture<Void> addFriend(UUID playerUUID, UUID friendUUID) {
        // Update cache immediately (both sides if loaded)
        friendCache.computeIfAbsent(playerUUID, k -> new HashSet<>()).add(friendUUID);
        friendCache.computeIfAbsent(friendUUID, k -> new HashSet<>()).add(playerUUID);

        return database.addFriend(playerUUID, friendUUID);
    }

    /**
     * Removes a mutual friendship, updating both cache and database.
     *
     * @param playerUUID UUID of player one
     * @param friendUUID UUID of player two
     * @return CompletableFuture that completes when the operation finishes
     */
    public CompletableFuture<Void> removeFriend(UUID playerUUID, UUID friendUUID) {
        // Update cache immediately
        if (friendCache.containsKey(playerUUID)) {
            friendCache.get(playerUUID).remove(friendUUID);
        }
        if (friendCache.containsKey(friendUUID)) {
            friendCache.get(friendUUID).remove(playerUUID);
        }

        return database.removeFriend(playerUUID, friendUUID);
    }

    // -----------------------------------------------
    // Helper
    // -----------------------------------------------

    /**
     * Resolves a UUID to a player name, checking online players first,
     * then falling back to {@link Bukkit#getOfflinePlayer(UUID)}.
     *
     * @param uuid the UUID to resolve
     * @return player name, or "Unknown" if unavailable
     */
    public String getPlayerName(UUID uuid) {
        var online = Bukkit.getPlayer(uuid);
        if (online != null) return online.getName();

        OfflinePlayer offline = Bukkit.getOfflinePlayer(uuid);
        String name = offline.getName();
        return name != null ? name : "Unknown";
    }

    /**
     * Returns the maximum friends a player is allowed.
     *
     * @return configured max-friends value
     */
    public int getMaxFriends() {
        return plugin.getConfig().getInt("max-friends", 50);
    }
}
