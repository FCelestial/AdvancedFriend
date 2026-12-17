package top.miragedge.friends.managers;

import top.miragedge.friends.MiragEdgeFriends;
import top.miragedge.friends.utils.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages pending friend requests.
 * Requests are stored in memory only and expire via scheduled tasks.
 */
public class RequestManager {

    private final MiragEdgeFriends plugin;

    /**
     * Pending friend requests.
     * Key = target UUID (the one who received the request)
     * Value = map of sender UUID → expiry task
     */
    private final Map<UUID, Map<UUID, BukkitTask>> friendRequests = new ConcurrentHashMap<>();

    public RequestManager(MiragEdgeFriends plugin) {
        this.plugin = plugin;
    }

    // -----------------------------------------------
    // Friend Requests
    // -----------------------------------------------

    /**
     * Sends a friend request from sender to target.
     * Schedules automatic expiry based on config.
     *
     * @param sender UUID of the player sending the request
     * @param target UUID of the player receiving the request
     */
    public void sendFriendRequest(UUID sender, UUID target) {
        int expireSeconds = plugin.getConfig().getInt("friend-request-expire", 60);

        // Clear any existing request from this sender to this target
        cancelFriendRequest(sender, target);

        Map<UUID, BukkitTask> targetRequests = friendRequests.computeIfAbsent(target, k -> new ConcurrentHashMap<>());

        BukkitTask task = null;
        if (expireSeconds > 0) {
            task = Bukkit.getScheduler().runTaskLater(plugin, () -> {
                // Expire the request
                expireFriendRequest(sender, target);
            }, expireSeconds * 20L);
        }

        targetRequests.put(sender, task);
    }

    /**
     * Checks whether a friend request exists from sender to target.
     */
    public boolean hasFriendRequest(UUID sender, UUID target) {
        Map<UUID, BukkitTask> requests = friendRequests.get(target);
        return requests != null && requests.containsKey(sender);
    }

    /**
     * Cancels and removes a friend request without notifying players.
     */
    public void cancelFriendRequest(UUID sender, UUID target) {
        Map<UUID, BukkitTask> requests = friendRequests.get(target);
        if (requests != null) {
            BukkitTask task = requests.remove(sender);
            if (task != null) task.cancel();
            if (requests.isEmpty()) friendRequests.remove(target);
        }
    }

    /**
     * Called when a request expires — notifies both parties.
     */
    private void expireFriendRequest(UUID sender, UUID target) {
        Map<UUID, BukkitTask> requests = friendRequests.get(target);
        if (requests != null) {
            requests.remove(sender);
            if (requests.isEmpty()) friendRequests.remove(target);
        }

        // Notify sender
        Player senderPlayer = Bukkit.getPlayer(sender);
        if (senderPlayer != null) {
            String targetName = plugin.getFriendManager().getPlayerName(target);
            ChatUtil.sendPrefixed(senderPlayer, plugin.getConfig().getString("messages.request-expired",
                "&c你发送给 &e%player% &c的好友请求已过期。").replace("%player%", targetName));
        }

        // Notify target
        Player targetPlayer = Bukkit.getPlayer(target);
        if (targetPlayer != null) {
            String senderName = plugin.getFriendManager().getPlayerName(sender);
            ChatUtil.sendPrefixed(targetPlayer, plugin.getConfig().getString("messages.request-expired-target",
                "&c来自 &e%player% &c的好友请求已过期。").replace("%player%", senderName));
        }
    }

    /**
     * Returns a set of UUIDs who have sent friend requests to the given player.
     */
    public Set<UUID> getPendingRequestsFor(UUID target) {
        Map<UUID, BukkitTask> requests = friendRequests.get(target);
        return requests != null ? Collections.unmodifiableSet(requests.keySet()) : Collections.emptySet();
    }

    /**
     * Returns the remaining seconds for a request (best-effort estimate).
     * Returns -1 if the request has no expiry or doesn't exist.
     */
    public int getExpireSeconds() {
        return plugin.getConfig().getInt("friend-request-expire", 60);
    }

    // -----------------------------------------------
    // Cleanup
    // -----------------------------------------------

    /**
     * Cancels all pending requests.
     * Called on plugin disable.
     */
    public void cancelAll() {
        friendRequests.values().forEach(m -> m.values().forEach(t -> { if (t != null) t.cancel(); }));
        friendRequests.clear();
    }
}