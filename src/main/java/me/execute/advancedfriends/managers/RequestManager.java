package me.execute.advancedfriends.managers;

import me.execute.advancedfriends.AdvancedFriends;
import me.execute.advancedfriends.utils.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages pending friend requests and teleport requests.
 * Requests are stored in memory only and expire via scheduled tasks.
 */
public class RequestManager {

    private final AdvancedFriends plugin;

    /**
     * Pending friend requests.
     * Key = target UUID (the one who received the request)
     * Value = map of sender UUID → expiry task
     */
    private final Map<UUID, Map<UUID, BukkitTask>> friendRequests = new ConcurrentHashMap<>();

    /**
     * Pending teleport requests.
     * Key = target UUID (the one who would accept)
     * Value = map of requester UUID → expiry task
     */
    private final Map<UUID, Map<UUID, BukkitTask>> teleportRequests = new ConcurrentHashMap<>();

    /**
     * Active teleport warmup tasks.
     * Key = teleporting player UUID → warmup task
     */
    private final Map<UUID, BukkitTask> warmupTasks = new ConcurrentHashMap<>();

    public RequestManager(AdvancedFriends plugin) {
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
                "&cYour friend request to &e%player% &chas expired.").replace("%player%", targetName));
        }

        // Notify target
        Player targetPlayer = Bukkit.getPlayer(target);
        if (targetPlayer != null) {
            String senderName = plugin.getFriendManager().getPlayerName(sender);
            ChatUtil.sendPrefixed(targetPlayer, plugin.getConfig().getString("messages.request-expired-target",
                "&cYour friend request from &e%player% &chas expired.").replace("%player%", senderName));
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
    // Teleport Requests
    // -----------------------------------------------

    /**
     * Sends a teleport request from requester to target.
     *
     * @param requester UUID of the player wanting to teleport
     * @param target    UUID of the player who must accept
     */
    public void sendTeleportRequest(UUID requester, UUID target) {
        cancelTeleportRequest(requester, target);

        Map<UUID, BukkitTask> targetRequests = teleportRequests.computeIfAbsent(target, k -> new ConcurrentHashMap<>());

        // TP requests expire in 30 seconds
        BukkitTask task = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Map<UUID, BukkitTask> reqs = teleportRequests.get(target);
            if (reqs != null) {
                reqs.remove(requester);
                if (reqs.isEmpty()) teleportRequests.remove(target);
            }
        }, 30 * 20L);

        targetRequests.put(requester, task);
    }

    public boolean hasTeleportRequest(UUID requester, UUID target) {
        Map<UUID, BukkitTask> requests = teleportRequests.get(target);
        return requests != null && requests.containsKey(requester);
    }

    public void cancelTeleportRequest(UUID requester, UUID target) {
        Map<UUID, BukkitTask> requests = teleportRequests.get(target);
        if (requests != null) {
            BukkitTask task = requests.remove(requester);
            if (task != null) task.cancel();
            if (requests.isEmpty()) teleportRequests.remove(target);
        }
    }

    /**
     * Returns the UUID of the first pending teleport requester for a target.
     * Used to process /tpaccept without specifying a name.
     */
    public Optional<UUID> getFirstTeleportRequester(UUID target) {
        Map<UUID, BukkitTask> requests = teleportRequests.get(target);
        if (requests == null || requests.isEmpty()) return Optional.empty();
        return Optional.of(requests.keySet().iterator().next());
    }

    // -----------------------------------------------
    // Teleport Warmup
    // -----------------------------------------------

    /**
     * Schedules a teleport warmup for a player.
     * If the player moves, the warmup is cancelled.
     *
     * @param requester the player to teleport
     * @param target    the player to teleport to
     */
    public void scheduleWarmup(Player requester, Player target) {
        int delay = plugin.getConfig().getInt("teleport-delay", 3);
        boolean cancelOnMove = plugin.getConfig().getBoolean("teleport-warmup-cancel-on-move", true);

        // Store initial location for move detection
        var startLoc = requester.getLocation().clone();

        BukkitTask warmup = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            warmupTasks.remove(requester.getUniqueId());

            if (!requester.isOnline() || !target.isOnline()) return;

            // Check if player moved
            if (cancelOnMove && !isSameBlock(requester.getLocation(), startLoc)) {
                ChatUtil.sendPrefixed(requester, plugin.getConfig()
                    .getString("messages.tp-cancelled-move", "&cTeleport cancelled — you moved!"));
                return;
            }

            requester.teleport(target.getLocation());
            String msg = plugin.getConfig().getString("messages.tp-success", "&aTeleported to &e%player%&a!")
                .replace("%player%", target.getName());
            ChatUtil.sendPrefixed(requester, msg);

        }, delay * 20L);

        // Cancel any existing warmup
        cancelWarmup(requester.getUniqueId());
        warmupTasks.put(requester.getUniqueId(), warmup);
    }

    public void cancelWarmup(UUID playerUUID) {
        BukkitTask task = warmupTasks.remove(playerUUID);
        if (task != null) task.cancel();
    }

    private boolean isSameBlock(org.bukkit.Location a, org.bukkit.Location b) {
        return a.getBlockX() == b.getBlockX()
            && a.getBlockY() == b.getBlockY()
            && a.getBlockZ() == b.getBlockZ();
    }

    // -----------------------------------------------
    // Cleanup
    // -----------------------------------------------

    /**
     * Cancels all pending requests and warmup tasks.
     * Called on plugin disable.
     */
    public void cancelAll() {
        friendRequests.values().forEach(m -> m.values().forEach(t -> { if (t != null) t.cancel(); }));
        teleportRequests.values().forEach(m -> m.values().forEach(t -> { if (t != null) t.cancel(); }));
        warmupTasks.values().forEach(BukkitTask::cancel);

        friendRequests.clear();
        teleportRequests.clear();
        warmupTasks.clear();
    }
}
