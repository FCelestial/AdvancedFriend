package me.execute.advancedfriends.listeners;

import me.execute.advancedfriends.AdvancedFriends;
import me.execute.advancedfriends.managers.SettingsManager;
import me.execute.advancedfriends.utils.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * Listens for player join and quit events.
 *
 * On join:
 *   1. Loads the player's friends into cache (async)
 *   2. Loads the player's settings into cache (async)
 *   3. Notifies online friends that this player joined
 *
 * On quit:
 *   1. Evicts player from friend and settings cache
 *   2. Cancels any pending teleport warmup
 */
public class PlayerJoinListener implements Listener {

    private final AdvancedFriends plugin;

    public PlayerJoinListener(AdvancedFriends plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();

        // Load friends and settings in parallel, then notify online friends
        plugin.getFriendManager().loadPlayer(player.getUniqueId()).thenRun(() ->
            plugin.getSettingsManager().loadPlayer(player.getUniqueId()).thenRun(() ->
                Bukkit.getScheduler().runTask(plugin, () -> notifyFriendsJoined(player))
            )
        );
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();

        // Unload caches
        plugin.getFriendManager().unloadPlayer(player.getUniqueId());
        plugin.getSettingsManager().unloadPlayer(player.getUniqueId());

        // Cancel any active warmup
        plugin.getRequestManager().cancelWarmup(player.getUniqueId());

        // Clean up GUI tracking
        plugin.getGuiManager().removePlayer(player.getUniqueId());
    }

    /**
     * Sends join notifications to all online friends who have the feature enabled.
     * Must be called on the main thread (friends are already cached at this point).
     *
     * @param joiningPlayer the player who just joined
     */
    private void notifyFriendsJoined(Player joiningPlayer) {
        plugin.getFriendManager().getFriends(joiningPlayer.getUniqueId()).thenAccept(friends -> {
            for (java.util.UUID friendUUID : friends) {
                Player friend = Bukkit.getPlayer(friendUUID);
                if (friend == null) continue;

                // Check if this friend has join notifications enabled
                if (!plugin.getSettingsManager().seesJoinMessages(friendUUID)) continue;

                String msg = plugin.getConfig().getString("messages.friend-join",
                    "&b%player% &ajoined the server!")
                    .replace("%player%", joiningPlayer.getName());

                ChatUtil.sendPrefixed(friend, msg);
                ChatUtil.playSound(friend, plugin.getConfig().getString("sounds.friend-join",
                    "ENTITY_PLAYER_LEVELUP"));
            }
        });
    }
}
