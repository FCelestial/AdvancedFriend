package top.miragedge.friends.gui;

import top.miragedge.friends.MiragEdgeFriends;
import top.miragedge.friends.utils.ChatUtil;
import top.miragedge.friends.utils.ItemBuilder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.UUID;

/**
 * 27-slot "add friend" instruction GUI.
 *
 * <p>Layout:</p>
 * <pre>
 *   slot 4  → 书本图标 (BOOK), lore explains how to add
 *   slot 13 → 点击添加 (WRITABLE_BOOK), closes GUI and prompts for /friend add
 *   slot 18 → 返回主菜单 (ARROW)
 * </pre>
 */
public final class AddFriendGUI {

    private AddFriendGUI() {}

    /**
     * Opens the add-friend GUI for the given player.
     *
     * @param player the player
     * @param plugin the plugin instance
     */
    public static void open(Player player, MiragEdgeFriends plugin) {
        UUID viewerUUID = player.getUniqueId();

        Inventory inv = Bukkit.createInventory(
                new FriendGUIHolder(GuiNavigator.PAGE_ADD_FRIEND, viewerUUID),
                27, ChatUtil.colorize("&0&l✦ &r<gradient:#FF8C00:#FFD700>添加好友</gradient>"));

        // Fill border
        ItemStack filler = new ItemBuilder(Material.BLACK_STAINED_GLASS_PANE)
                .name(" ")
                .build();
        for (int i = 0; i < 27; i++) {
            inv.setItem(i, filler);
        }

        // Instruction book
        inv.setItem(4, new ItemBuilder(Material.BOOK)
                .name("&e&l添加好友说明")
                .lore(
                        "&7通过玩家名添加好友",
                        "&7对方需要接受你的请求",
                        "&7才能成为好友",
                        "",
                        "&7提示: 你也可以在聊天框输入",
                        "&f/friend add <玩家名>"
                )
                .build());

        // Add button
        inv.setItem(13, new ItemBuilder(Material.WRITABLE_BOOK)
                .name("&a&l点击添加好友")
                .lore("&7点击后关闭页面，输入玩家名", "", "&a左键点击 &8» &7输入玩家名")
                .glow()
                .build());

        // Back button
        inv.setItem(18, new ItemBuilder(Material.ARROW)
                .name("&f返回主菜单")
                .lore("&7点击返回好友主菜单")
                .build());

        player.openInventory(inv);
    }
}