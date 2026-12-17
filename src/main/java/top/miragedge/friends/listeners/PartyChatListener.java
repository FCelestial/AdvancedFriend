package top.miragedge.friends.listeners;

import top.miragedge.friends.MiragEdgeFriends;
import top.miragedge.friends.party.Party;
import top.miragedge.friends.party.PartyManager;
import top.miragedge.friends.utils.ChatUtil;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

/**
 * Intercepts chat messages and routes them to party chat
 * if the player has always-chat mode enabled.
 */
public class PartyChatListener implements Listener {

    private final MiragEdgeFriends plugin;

    public PartyChatListener(MiragEdgeFriends plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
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
        String message = PlainTextComponentSerializer.plainText().serialize(event.message());

        // Run on main thread since sendPartyChat touches Bukkit API
        plugin.getServer().getScheduler().runTask(plugin, () ->
                pm.sendPartyChat(party, player, message)
        );
    }
}