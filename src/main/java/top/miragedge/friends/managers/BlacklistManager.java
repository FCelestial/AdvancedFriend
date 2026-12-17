package top.miragedge.friends.managers;

import top.miragedge.friends.MiragEdgeFriends;
import top.miragedge.friends.storage.Database;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;

/**
 * Manages player blacklists.
 * All methods return CompletableFuture for async operation.
 * Includes an in-memory cache for fast lookups during chat/request checks.
 */
public class BlacklistManager {

    private final MiragEdgeFriends plugin;
    private final Database database;

    /**
     * In-memory cache: playerUUID → set of blocked player UUIDs.
     * Populated lazily and kept up-to-date on mutations.
     */
    private final Map<UUID, Set<UUID>> blacklistCache = new ConcurrentHashMap<>();

    public BlacklistManager(MiragEdgeFriends plugin, Database database) {
        this.plugin = plugin;
        this.database = database;
    }

    /**
     * Loads a player's blacklist into the cache.
     * Should be called when a player joins.
     *
     * @param playerUUID UUID of the player
     * @return CompletableFuture that completes when the cache is loaded
     */
    public CompletableFuture<Void> loadPlayer(UUID playerUUID) {
        return database.getBlacklist(playerUUID).thenAccept(blocked ->
            blacklistCache.put(playerUUID, new HashSet<>(blocked))
        );
    }

    /**
     * Evicts a player's blacklist from the cache.
     * Should be called when a player quits.
     *
     * @param playerUUID UUID of the player
     */
    public void unloadPlayer(UUID playerUUID) {
        blacklistCache.remove(playerUUID);
    }

    /**
     * Checks whether a player has blocked another.
     * Uses cached data if available, otherwise falls back to database.
     *
     * @param playerUUID UUID of the player who may have blocked
     * @param blockedUUID UUID of the potentially blocked player
     * @return CompletableFuture resolving to true if blocked
     */
    public CompletableFuture<Boolean> isBlocked(UUID playerUUID, UUID blockedUUID) {
        if (blacklistCache.containsKey(playerUUID)) {
            return CompletableFuture.completedFuture(
                blacklistCache.get(playerUUID).contains(blockedUUID)
            );
        }
        // Fall back to DB and cache the result
        return database.isBlocked(playerUUID, blockedUUID).thenApply(blocked -> {
            if (blocked) {
                blacklistCache.computeIfAbsent(playerUUID, k -> new HashSet<>()).add(blockedUUID);
            }
            return blocked;
        });
    }

    /**
     * Checks if either player has blocked the other (mutual check).
     * Useful for request/chat permission checks.
     *
     * @param uuid1 UUID of the first player
     * @param uuid2 UUID of the second player
     * @return CompletableFuture resolving to true if either has blocked the other
     */
    public CompletableFuture<Boolean> isEitherBlocked(UUID uuid1, UUID uuid2) {
        return isBlocked(uuid1, uuid2).thenCompose(blocked1 -> {
            if (blocked1) return CompletableFuture.completedFuture(true);
            return isBlocked(uuid2, uuid1);
        });
    }

    /**
     * Blocks a player, updating both cache and database.
     *
     * @param playerUUID UUID of the player doing the blocking
     * @param blockedUUID UUID of the player to block
     * @return CompletableFuture that completes when the operation finishes
     */
    public CompletableFuture<Void> blockPlayer(UUID playerUUID, UUID blockedUUID) {
        // Update cache immediately
        blacklistCache.computeIfAbsent(playerUUID, k -> new HashSet<>()).add(blockedUUID);
        return database.blockPlayer(playerUUID, blockedUUID);
    }

    /**
     * Unblocks a player, updating both cache and database.
     *
     * @param playerUUID UUID of the player doing the unblocking
     * @param blockedUUID UUID of the player to unblock
     * @return CompletableFuture that completes when the operation finishes
     */
    public CompletableFuture<Void> unblockPlayer(UUID playerUUID, UUID blockedUUID) {
        // Update cache immediately
        if (blacklistCache.containsKey(playerUUID)) {
            blacklistCache.get(playerUUID).remove(blockedUUID);
        }
        return database.unblockPlayer(playerUUID, blockedUUID);
    }

    /**
     * Gets the blacklist for a player.
     * Uses cached data if available, otherwise falls back to database.
     *
     * @param playerUUID UUID of the player
     * @return CompletableFuture resolving to a list of blocked player UUIDs
     */
    public CompletableFuture<List<UUID>> getBlacklist(UUID playerUUID) {
        if (blacklistCache.containsKey(playerUUID)) {
            return CompletableFuture.completedFuture(
                List.copyOf(blacklistCache.get(playerUUID))
            );
        }
        return database.getBlacklist(playerUUID).thenApply(blocked -> {
            blacklistCache.put(playerUUID, new HashSet<>(blocked));
            return blocked;
        });
    }

    /**
     * Gets the number of players blocked by the given player.
     *
     * @param playerUUID UUID of the player
     * @return CompletableFuture resolving to the block count
     */
    public CompletableFuture<Integer> getBlockCount(UUID playerUUID) {
        return getBlacklist(playerUUID).thenApply(List::size);
    }
}