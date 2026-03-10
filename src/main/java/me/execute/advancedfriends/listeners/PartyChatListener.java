package me.execute.advancedfriends.listeners;

import me.execute.advancedfriends.AdvancedFriends;
import me.execute.advancedfriends.party.Party;
import me.execute.advancedfriends.party.PartyManager;
import me.execute.advancedfriends.utils.ChatUtil;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;

/**
 * Intercepts chat messages and routes them to party chat
 * if the player has always-chat mode enabled.
 */
public class PartyChatListener implements Listener {

    private final AdvancedFriends plugin;

    public PartyChatListener(AdvancedFriends plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        PartyManager pm = plugin.getPartyManager();

        if (!pm.isAlwaysChat(player.getUniqueId())) return;

        Party party = pm.getParty(player.getUniqueId());
        if (party == null) {
            // No longer in party, disable always-chat
            pm.setAlwaysChat(player.getUniqueId(), false);
            return;
        }

        // Cancel normal chat and route to party
        event.setCancelled(true);
        String message = event.getMessage();

        // Run on main thread since sendPartyChat touches Bukkit API
        plugin.getServer().getScheduler().runTask(plugin, () ->
                pm.sendPartyChat(party, player, message)
        );
    }
}