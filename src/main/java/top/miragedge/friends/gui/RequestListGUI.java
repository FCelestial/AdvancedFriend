package top.miragedge.friends.gui;

import top.miragedge.friends.MiragEdgeFriends;
import top.miragedge.friends.utils.ChatUtil;
import top.miragedge.friends.utils.ItemBuilder;
import top.miragedge.friends.utils.SkullUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 54-slot request list GUI showing pending friend requests.
 *
 * <p>Each request is displayed as a player head. Left-click to accept,
 * right-click to deny.</p>
 *
 * <pre>
 *   slots 9-44 → pending request heads (left=accept, right=deny)
 *   slot  45   → 返回主菜单 (ARROW)
 * </pre>
 */
public final class RequestListGUI {

    private RequestListGUI() {}

    /**
     * Opens the request list for the given player.
     *
     * @param player the player
     * @param plugin the plugin instance
     */
    public static void open(Player player, MiragEdgeFriends plugin) {
        UUID viewerUUID = player.getUniqueId();
        Set<UUID> pending = plugin.getRequestManager().getPendingRequestsFor(viewerUUID);

        Inventory inv = Bukkit.createInventory(
                new FriendGUIHolder(GuiNavigator.PAGE_REQUESTS, viewerUUID),
                54, ChatUtil.colorize("&0&l✦ &r<gradient:#FF8C00:#FFD700>好友请求</gradient>"));

        // Fill border
        ItemStack filler = new ItemBuilder(Material.BLACK_STAINED_GLASS_PANE)
                .name(" ")
                .build();
        for (int i = 0; i < 54; i++) {
            inv.setItem(i, filler);
        }

        if (pending.isEmpty()) {
            inv.setItem(22, new ItemBuilder(Material.BARRIER)
                    .name("&7暂无待处理的请求")
                    .lore("&7目前没有收到好友请求", "", "&7你可以通过添加好友来结交新朋友")
                    .build());
        } else {
            int slot = 9;
            List<UUID> sorted = new ArrayList<>(pending);
            for (UUID senderUUID : sorted) {
                if (slot >= 44) break;
                String senderName = plugin.getFriendManager().getPlayerName(senderUUID);

                inv.setItem(slot, new ItemBuilder(SkullUtil.createSkull(senderName, senderUUID))
                        .name("&e&l" + senderName)
                        .lore(
                                "&7想与你成为好友",
                                "",
                                "&a左键点击 &8» &a接受请求",
                                "&c右键点击 &8» &c拒绝请求"
                        )
                        .glow()
                        .build());
                slot++;
            }
        }

        // Back button
        inv.setItem(45, new ItemBuilder(Material.ARROW)
                .name("&f返回主菜单")
                .lore("&7左键点击 &8» &7返回好友主菜单")
                .build());

        player.openInventory(inv);
    }
}