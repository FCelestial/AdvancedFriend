package me.execute.advancedfriends.listeners;

import me.execute.advancedfriends.AdvancedFriends;
import me.execute.advancedfriends.managers.GUIManager;
import me.execute.advancedfriends.utils.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.UUID;

/**
 * Handles click interactions in the AdvancedFriends GUI.
 *
 * Click mappings:
 *   Left click  → Send private message (/fmsg)
 *   Right click → Send teleport request (/friend tp)
 *   Shift click → Remove friend (/friend remove)
 *   Middle click → Send party invite (/friend party)
 *   Navigation items → page change
 */
public class InventoryClickListener implements Listener {

    private final AdvancedFriends plugin;

    public InventoryClickListener(AdvancedFriends plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;

        Inventory inv = event.getInventory();
        InventoryHolder holder = inv.getHolder();

        // Only process our own GUI
        if (!(holder instanceof GUIManager.FriendsHolder friendsHolder)) return;

        // Cancel ALL clicks in our GUI to prevent item stealing
        event.setCancelled(true);

        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType() == Material.AIR) return;

        int slot = event.getRawSlot();
        int size  = inv.getSize();

        // Navigation slots
        int prevSlot = plugin.getConfig().getInt("gui.prev-page-slot", 48);
        int infoSlot = plugin.getConfig().getInt("gui.info-slot", 49);
        int nextSlot = plugin.getConfig().getInt("gui.next-page-slot", 50);

        if (slot >= size - 9) {
            // Bottom navigation row
            if (slot == prevSlot && friendsHolder.getPage() > 0) {
                plugin.getGuiManager().openGUI(player, friendsHolder.getPage() - 1);
            } else if (slot == nextSlot) {
                plugin.getGuiManager().openGUI(player, friendsHolder.getPage() + 1);
            }
            return;
        }

        // A friend head was clicked — resolve which friend
        UUID friendUUID = resolveClickedFriend(clicked, slot, friendsHolder);
        if (friendUUID == null) return;

        String friendName = plugin.getFriendManager().getPlayerName(friendUUID);
        ClickType clickType = event.getClick();

        ChatUtil.playSound(player, plugin.getConfig().getString("sounds.gui-click", "UI_BUTTON_CLICK"));

        switch (clickType) {
            case LEFT -> {
                // Open private message prompt — just pre-fill the command for convenience
                player.closeInventory();
                ChatUtil.sendPrefixed(player, "&7Type &e/fmsg " + friendName + " <message> &7to send a message.");
            }
            case RIGHT -> {
                // Send teleport request
                player.closeInventory();
                player.performCommand("friend tp " + friendName);
            }
            case SHIFT_LEFT, SHIFT_RIGHT -> {
                // Remove friend (with confirmation step via command for safety)
                player.closeInventory();
                player.performCommand("friend remove " + friendName);
            }
            case MIDDLE -> {
                // Party invite — delegate to PartySubCommand
                final String finalFriendName = friendName;
                player.closeInventory();
                Bukkit.getScheduler().runTask(plugin, () ->
                        new me.execute.advancedfriends.commands.PartySubCommand(plugin)
                                .handle(player, new String[]{"party", "invite", finalFriendName})
                );
            }
            default -> { /* Ignore other click types */ }
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof GUIManager.FriendsHolder) {
            plugin.getGuiManager().removePlayer(event.getPlayer().getUniqueId());
        }
    }

    /**
     * Attempts to resolve a friend UUID from a clicked skull item.
     *
     * @param item   the clicked item
     * @param slot   the inventory slot
     * @param holder the GUI holder
     * @return the friend's UUID, or null if unresolvable
     */
    private UUID resolveClickedFriend(ItemStack item, int slot, GUIManager.FriendsHolder holder) {
        if (item.getType() != Material.PLAYER_HEAD) return null;

        // Calculate which friend this slot corresponds to
        int friendsPerPage = plugin.getConfig().getInt("gui.friends-per-page", 45);
        int page = holder.getPage();
        int index = page * friendsPerPage + slot;

        var friends = holder.getFriends();
        if (index < 0 || index >= friends.size()) return null;

        return friends.get(index);
    }
}