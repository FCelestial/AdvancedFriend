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
 * Manages friend groups and notes.
 * Allows players to organize friends into named groups and set personal notes.
 * All methods return CompletableFuture for async operation.
 */
public class FriendGroupManager {

    private final MiragEdgeFriends plugin;
    private final Database database;

    /**
     * In-memory cache: playerUUID → set of groups.
     */
    private final Map<UUID, Set<String>> groupCache = new ConcurrentHashMap<>();

    /**
     * In-memory cache: "playerUUID:friendUUID" → group name.
     */
    private final Map<String, String> memberGroupCache = new ConcurrentHashMap<>();

    public FriendGroupManager(MiragEdgeFriends plugin, Database database) {
        this.plugin = plugin;
        this.database = database;
    }

    /**
     * Loads a player's group data into the cache.
     * Should be called when a player joins.
     *
     * @param playerUUID UUID of the player
     * @return CompletableFuture that completes when the cache is loaded
     */
    public CompletableFuture<Void> loadPlayer(UUID playerUUID) {
        return database.getGroups(playerUUID).thenAccept(groups ->
            groupCache.put(playerUUID, new HashSet<>(groups))
        );
    }

    /**
     * Evicts a player's group data from the cache.
     * Should be called when a player quits.
     *
     * @param playerUUID UUID of the player
     */
    public void unloadPlayer(UUID playerUUID) {
        groupCache.remove(playerUUID);
        // Clean up member group cache entries for this player
        memberGroupCache.keySet().removeIf(key -> key.startsWith(playerUUID.toString() + ":"));
    }

    // -----------------------------------------------
    // Group management
    // -----------------------------------------------

    /**
     * Creates a new friend group.
     *
     * @param playerUUID UUID of the player
     * @param groupName  name of the group
     * @return CompletableFuture that completes when the operation finishes
     */
    public CompletableFuture<Void> createGroup(UUID playerUUID, String groupName) {
        groupCache.computeIfAbsent(playerUUID, k -> new HashSet<>()).add(groupName);
        return database.createGroup(playerUUID, groupName);
    }

    /**
     * Deletes a friend group, resetting members to the default group.
     *
     * @param playerUUID UUID of the player
     * @param groupName  name of the group to delete
     * @return CompletableFuture that completes when the operation finishes
     */
    public CompletableFuture<Void> deleteGroup(UUID playerUUID, String groupName) {
        if (groupCache.containsKey(playerUUID)) {
            groupCache.get(playerUUID).remove(groupName);
        }
        // Clean up member group cache entries for this group
        String prefix = playerUUID.toString() + ":";
        memberGroupCache.entrySet().removeIf(entry ->
            entry.getKey().startsWith(prefix) && entry.getValue().equals(groupName)
        );
        return database.deleteGroup(playerUUID, groupName);
    }

    /**
     * Sets the group for a friend relationship.
     *
     * @param playerUUID UUID of the player
     * @param friendUUID UUID of the friend
     * @param groupName  name of the group
     * @return CompletableFuture that completes when the operation finishes
     */
    public CompletableFuture<Void> setFriendGroup(UUID playerUUID, UUID friendUUID, String groupName) {
        String key = playerUUID.toString() + ":" + friendUUID.toString();
        memberGroupCache.put(key, groupName);
        return database.setFriendGroup(playerUUID, friendUUID, groupName);
    }

    /**
     * Gets the group name for a friend relationship.
     *
     * @param playerUUID UUID of the player
     * @param friendUUID UUID of the friend
     * @return CompletableFuture resolving to the group name, or null if not set
     */
    public CompletableFuture<String> getFriendGroup(UUID playerUUID, UUID friendUUID) {
        String key = playerUUID.toString() + ":" + friendUUID.toString();
        if (memberGroupCache.containsKey(key)) {
            return CompletableFuture.completedFuture(memberGroupCache.get(key));
        }
        return database.getFriendGroup(playerUUID, friendUUID).thenApply(group -> {
            if (group != null) {
                memberGroupCache.put(key, group);
            }
            return group;
        });
    }

    /**
     * Gets all groups for a player.
     *
     * @param playerUUID UUID of the player
     * @return CompletableFuture resolving to a list of group names
     */
    public CompletableFuture<List<String>> getGroups(UUID playerUUID) {
        if (groupCache.containsKey(playerUUID)) {
            return CompletableFuture.completedFuture(
                List.copyOf(groupCache.get(playerUUID))
            );
        }
        return database.getGroups(playerUUID).thenApply(groups -> {
            groupCache.put(playerUUID, new HashSet<>(groups));
            return groups;
        });
    }

    /**
     * Gets all members of a specific group.
     *
     * @param playerUUID UUID of the player
     * @param groupName  name of the group
     * @return CompletableFuture resolving to a list of friend UUIDs in the group
     */
    public CompletableFuture<List<UUID>> getGroupMembers(UUID playerUUID, String groupName) {
        return database.getGroupMembers(playerUUID, groupName);
    }

    // -----------------------------------------------
    // Note management
    // -----------------------------------------------

    /**
     * Sets a note for a friend relationship.
     *
     * @param playerUUID UUID of the player
     * @param friendUUID UUID of the friend
     * @param note       the note text
     * @return CompletableFuture that completes when the operation finishes
     */
    public CompletableFuture<Void> setNote(UUID playerUUID, UUID friendUUID, String note) {
        return database.setNote(playerUUID, friendUUID, note);
    }

    /**
     * Gets the note for a friend relationship.
     *
     * @param playerUUID UUID of the player
     * @param friendUUID UUID of the friend
     * @return CompletableFuture resolving to the note text, or empty string if not set
     */
    public CompletableFuture<String> getNote(UUID playerUUID, UUID friendUUID) {
        return database.getNote(playerUUID, friendUUID);
    }

    /**
     * Removes the note for a friend relationship.
     *
     * @param playerUUID UUID of the player
     * @param friendUUID UUID of the friend
     * @return CompletableFuture that completes when the operation finishes
     */
    public CompletableFuture<Void> removeNote(UUID playerUUID, UUID friendUUID) {
        return database.removeNote(playerUUID, friendUUID);
    }
}