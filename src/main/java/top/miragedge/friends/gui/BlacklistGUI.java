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

import java.util.List;
import java.util.UUID;

/**
 * 27-slot blacklist GUI.
 *
 * <p>Each blocked player is shown as a head; right-click to remove from blacklist.</p>
 * <pre>
 *   slot 4  → 添加黑名单 (WRITABLE_BOOK)
 *   slots 11-15, 20-24 → blocked player heads (right-click to remove)
 *   slot 18 → 返回主菜单 (ARROW)
 * </pre>
 */
public final class BlacklistGUI {

    private BlacklistGUI() {}

    /**
     * Opens the blacklist GUI for the given player.
     *
     * @param player the player
     * @param plugin the plugin instance
     */
    public static void open(Player player, MiragEdgeFriends plugin) {
        UUID viewerUUID = player.getUniqueId();

        plugin.getBlacklistManager().getBlacklist(viewerUUID).thenAccept(blockedPlayers -> {
            Bukkit.getScheduler().runTask(plugin, () -> {
                Inventory inv = Bukkit.createInventory(
                        new FriendGUIHolder(GuiNavigator.PAGE_BLACKLIST, viewerUUID),
                        27, ChatUtil.colorize("&0&l✦ &r<gradient:#FF8C00:#FFD700>黑名单</gradient>"));

                // Fill border
                ItemStack filler = new ItemBuilder(Material.BLACK_STAINED_GLASS_PANE)
                        .name(" ")
                        .build();
                for (int i = 0; i < 27; i++) {
                    inv.setItem(i, filler);
                }

                // Add button
                inv.setItem(4, new ItemBuilder(Material.WRITABLE_BOOK)
                        .name("&c&l添加黑名单")
                        .lore("&7屏蔽不想交往的玩家", "", "&c左键点击 &8» &7输入玩家名")
                        .glow()
                        .build());

                // Blacklist contents (rows 1-2, keeping slot 18 for the back button)
                if (blockedPlayers == null || blockedPlayers.isEmpty()) {
                    inv.setItem(13, new ItemBuilder(Material.BARRIER)
                            .name("&7黑名单为空")
                            .lore("&7点击上方按钮添加玩家")
                            .build());
                } else {
                    int[] slots = {11, 12, 13, 14, 15, 20, 21, 22, 23, 24};
                    int idx = 0;
                    for (UUID blockedUUID : blockedPlayers) {
                        if (idx >= slots.length) break;
                        String blockedName = plugin.getFriendManager().getPlayerName(blockedUUID);
                        inv.setItem(slots[idx++], new ItemBuilder(SkullUtil.createSkull(blockedName, blockedUUID))
                                .name("&c&l" + blockedName)
                                .lore(
                                        "&c⚠ 已屏蔽",
                                        "",
                                        "&7右键点击 &8» &c移出黑名单"
                                )
                                .build());
                    }
                    // 如果黑名单太多，显示提示
                    if (blockedPlayers.size() > slots.length) {
                        inv.setItem(22, new ItemBuilder(Material.ENDER_EYE)
                                .name("&c&l更多...")
                                .lore("&7还有 &f" + (blockedPlayers.size() - slots.length) + " &7位已屏蔽玩家", "&7请使用命令管理")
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