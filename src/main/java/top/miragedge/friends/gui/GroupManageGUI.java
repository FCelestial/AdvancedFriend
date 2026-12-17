package top.miragedge.friends.gui;

import top.miragedge.friends.MiragEdgeFriends;
import top.miragedge.friends.utils.ChatUtil;
import top.miragedge.friends.utils.ItemBuilder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.UUID;

/**
 * 27-slot group management GUI.
 *
 * <p>Layout:</p>
 * <pre>
 *   slot 4  → 创建新分组 (WRITABLE_BOOK)
 *   slots 11-15, 20-24 → each group as a BOOK, click to view members
 *   slot 18 → 返回主菜单 (ARROW)
 * </pre>
 */
public final class GroupManageGUI {

    private GroupManageGUI() {}

    /**
     * Opens the group management GUI for the given player.
     *
     * @param player the player
     * @param plugin the plugin instance
     */
    public static void open(Player player, MiragEdgeFriends plugin) {
        UUID viewerUUID = player.getUniqueId();

        plugin.getFriendGroupManager().getGroups(viewerUUID).thenAccept(groupNames -> {
            Bukkit.getScheduler().runTask(plugin, () -> {
                Inventory inv = Bukkit.createInventory(
                        new FriendGUIHolder(GuiNavigator.PAGE_GROUPS, viewerUUID),
                        27, ChatUtil.colorize("&0&l✦ &r<gradient:#FF8C00:#FFD700>分组管理</gradient>"));

                // Fill border
                ItemStack filler = new ItemBuilder(Material.BLACK_STAINED_GLASS_PANE)
                        .name(" ")
                        .build();
                for (int i = 0; i < 27; i++) {
                    inv.setItem(i, filler);
                }

                // Create group button
                inv.setItem(4, new ItemBuilder(Material.WRITABLE_BOOK)
                        .name("&e&l创建新分组")
                        .lore("&7创建一个新的好友分组", "", "&e左键点击 &8» &7输入分组名称")
                        .glow()
                        .build());

                // Group list (rows 1-2, keeping slot 18 for the back button)
                if (groupNames == null || groupNames.isEmpty()) {
                    inv.setItem(13, new ItemBuilder(Material.BARRIER)
                            .name("&7暂无分组")
                            .lore("&7点击上方按钮创建第一个分组")
                            .build());
                } else {
                    int[] slots = {11, 12, 13, 14, 15, 20, 21, 22, 23, 24};
                    int idx = 0;
                    for (String groupName : groupNames) {
                        if (idx >= slots.length) break;
                        inv.setItem(slots[idx++], new ItemBuilder(Material.BOOK)
                                .name("&d&l" + groupName)
                                .lore("&7左键点击 &8» &7查看该分组的好友")
                                .build());
                    }
                    // 如果分组太多，显示提示
                    if (groupNames.size() > slots.length) {
                        inv.setItem(22, new ItemBuilder(Material.ENDER_EYE)
                                .name("&b&l更多分组...")
                                .lore("&7还有 &f" + (groupNames.size() - slots.length) + " &7个分组", "&7请使用命令管理")
                                .build());
                    }
                }

                // Back button
                inv.setItem(18, new ItemBuilder(Material.ARROW)
                        .name("&f返回主菜单")
                        .lore("&7点击返回好友主菜单")
                        .build());

                player.openInventory(inv);
            });
        });
    }
}