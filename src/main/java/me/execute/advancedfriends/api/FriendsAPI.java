package me.execute.advancedfriends.api;

import me.execute.advancedfriends.managers.FriendManager;
import me.execute.advancedfriends.managers.SettingsManager;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Public API for AdvancedFriends.
 *
 * Other plugins can obtain an instance via:
 * <pre>{@code
 *   AdvancedFriends af = (AdvancedFriends) Bukkit.getPluginManager().getPlugin("AdvancedFriends");
 *   if (af != null) {
 *       FriendsAPI api = af.getAPI();
 *   }
 * }</pre>
 */
public class FriendsAPI {

    private final FriendManager friendManager;
    private final SettingsManager settingsManager;

    public FriendsAPI(FriendManager friendManager, SettingsManager settingsManager) {
        this.friendManager  = friendManager;
        this.settingsManager = settingsManager;
    }

    // -----------------------------------------------
    // Friend queries
    // -----------------------------------------------

    /**
     * Checks whether two players are friends.
     *
     * @param playerUUID UUID of the first player
     * @param friendUUID UUID of the second player
     * @return CompletableFuture resolving to true if they are friends
     */
    public CompletableFuture<Boolean> areFriends(UUID playerUUID, UUID friendUUID) {
        return friendManager.areFriends(playerUUID, friendUUID);
    }

    /**
     * Returns all friend UUIDs for a given player.
     *
     * @param playerUUID the player's UUID
     * @return CompletableFuture resolving to an unmodifiable set of friend UUIDs
     */
    public CompletableFuture<Set<UUID>> getFriends(UUID playerUUID) {
        return friendManager.getFriends(playerUUID);
    }

    /**
     * Returns the total number of friends a player has.
     *
     * @param playerUUID the player's UUID
     * @return CompletableFuture resolving to the count
     */
    public CompletableFuture<Integer> getFriendCount(UUID playerUUID) {
        return friendManager.getFriendCount(playerUUID);
    }

    /**
     * Returns the number of online friends a player has.
     *
     * @param playerUUID the player's UUID
     * @return CompletableFuture resolving to the count
     */
    public CompletableFuture<Integer> getOnlineFriendCount(UUID playerUUID) {
        return friendManager.getOnlineFriendCount(playerUUID);
    }

    // -----------------------------------------------
    // Friend mutations
    // -----------------------------------------------

    /**
     * Programmatically adds a mutual friendship.
     * Note: this bypasses the request system and friend limits.
     *
     * @param playerUUID UUID of player one
     * @param friendUUID UUID of player two
     * @return CompletableFuture that completes when done
     */
    public CompletableFuture<Void> addFriend(UUID playerUUID, UUID friendUUID) {
        return friendManager.addFriend(playerUUID, friendUUID);
    }

    /**
     * Programmatically removes a mutual friendship.
     *
     * @param playerUUID UUID of player one
     * @param friendUUID UUID of player two
     * @return CompletableFuture that completes when done
     */
    public CompletableFuture<Void> removeFriend(UUID playerUUID, UUID friendUUID) {
        return friendManager.removeFriend(playerUUID, friendUUID);
    }

    // -----------------------------------------------
    // Settings
    // -----------------------------------------------

    /**
     * Returns whether a player is accepting friend requests.
     *
     * @param playerUUID the player's UUID
     * @return true if requests are enabled
     */
    public boolean acceptsRequests(UUID playerUUID) {
        return settingsManager.acceptsRequests(playerUUID);
    }

    /**
     * Returns whether a player sees join notifications.
     *
     * @param playerUUID the player's UUID
     * @return true if notifications are enabled
     */
    public boolean seesJoinMessages(UUID playerUUID) {
        return settingsManager.seesJoinMessages(playerUUID);
    }

    /**
     * Returns whether a player accepts teleport requests from friends.
     *
     * @param playerUUID the player's UUID
     * @return true if teleport requests are enabled
     */
    public boolean acceptsTeleport(UUID playerUUID) {
        return settingsManager.acceptsTeleport(playerUUID);
    }

    /**
     * Returns whether a player accepts party invites from friends.
     *
     * @param playerUUID the player's UUID
     * @return true if party invites are enabled
     */
    public boolean acceptsParty(UUID playerUUID) {
        return settingsManager.acceptsParty(playerUUID);
    }
}
