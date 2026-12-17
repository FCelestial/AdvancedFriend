package top.miragedge.friends.gui;

import top.miragedge.friends.MiragEdgeFriends;
import top.miragedge.friends.utils.ChatUtil;
import top.miragedge.friends.utils.ItemBuilder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/**
 * 54-slot main menu for the friends system.
 *
 * <p>Layout (bottom border reserved for navigation/decor):</p>
 * <pre>
 *   slot 10  → 好友列表    (PLAYER_HEAD)
 *   slot 12  → 添加好友    (WRITABLE_BOOK)
 *   slot 14  → 请求列表    (FILLED_MAP)
 *   slot 16  → 设置        (COMPARATOR)
 *   slot 8   → 离线留言    (BOOK / REDSTONE_BLOCK 有未读时)
 *   slot 28  → 生日设置    (CLOCK)
 *   slot 30  → 分组管理    (NAME_TAG)
 *   slot 32  → 黑名单      (BARRIER)
 *   slot 49  → 返回主菜单  (OAK_DOOR)
 * </pre>
 */
public final class MainMenuGUI {

    private MainMenuGUI() {}

    /**
     * Opens the main menu, pushing the previous page onto the navigation stack.
     *
     * @param player the player to open the menu for
     * @param plugin the plugin instance
     */
    public static void open(Player player, MiragEdgeFriends plugin) {
        // 避免重复 push 同一页面
        if (plugin.getGuiNavigator().peek(player.getUniqueId()).map(p -> p.equals(GuiNavigator.PAGE_MAIN)).orElse(false)) {
            // Already on main menu, just reopen
        } else {
            plugin.getGuiNavigator().push(player.getUniqueId(), GuiNavigator.PAGE_MAIN);
        }

        // 异步获取未读留言数
        plugin.getOfflineMessageManager().getUnreadCount(player.getUniqueId()).thenAccept(unreadCount -> {
            Bukkit.getScheduler().runTask(plugin, () ->
                    buildAndOpen(player, plugin, unreadCount));
        }).exceptionally(ex -> {
            Bukkit.getScheduler().runTask(plugin, () ->
                    buildAndOpen(player, plugin, 0));
            return null;
        });
    }

    private static void buildAndOpen(Player player, MiragEdgeFriends plugin, int unreadCount) {
        Inventory inv = Bukkit.createInventory(
                new FriendGUIHolder(GuiNavigator.PAGE_MAIN, player.getUniqueId()),
                54, ChatUtil.colorize("&0&l✦ &r<gradient:#FF8C00:#FFD700>Friends 主菜单</gradient>"));

        fillBorder(inv);

        inv.setItem(10, new ItemBuilder(Material.PLAYER_HEAD)
                .name("&e&l好友列表")
                .lore("&7查看和管理你的好友", "", "&e左键点击 &8» &7打开好友列表")
                .glow()
                .build());

        inv.setItem(12, new ItemBuilder(Material.WRITABLE_BOOK)
                .name("&e&l添加好友")
                .lore("&7向其他玩家发送好友请求", "", "&e左键点击 &8» &7输入玩家名")
                .build());

        inv.setItem(14, new ItemBuilder(Material.FILLED_MAP)
                .name("&e&l好友请求")
                .lore("&7查看待处理的好友请求", "", "&e左键点击 &8» &7处理请求")
                .glow()
                .build());

        inv.setItem(16, new ItemBuilder(Material.COMPARATOR)
                .name("&b&l设置")
                .lore("&7调整好友功能开关", "", "&b左键点击 &8» &7打开设置")
                .build());

        // 离线留言入口 (特殊高亮)
        boolean hasUnread = unreadCount > 0;
        inv.setItem(8, new ItemBuilder(hasUnread ? Material.REDSTONE_BLOCK : Material.BOOK)
                .name((hasUnread ? "&c&l★ " : "&b&l") + "离线留言")
                .lore(
                        "&7查看好友离线时留下的留言",
                        hasUnread ? "&c你有 &f" + unreadCount + " &c条未读留言！" : "&7暂无未读留言",
                        "",
                        hasUnread ? "&c点击查看" : "&7左键点击打开"
                )
                .build());

        inv.setItem(28, new ItemBuilder(Material.CLOCK)
                .name("&d&l生日设置")
                .lore("&7设置你的生日信息", "", "&d左键点击 &8» &7管理生日")
                .build());

        inv.setItem(30, new ItemBuilder(Material.NAME_TAG)
                .name("&d&l分组管理")
                .lore("&7管理好友分组", "", "&d左键点击 &8» &7管理分组")
                .build());

        inv.setItem(32, new ItemBuilder(Material.BARRIER)
                .name("&c&l黑名单")
                .lore("&7管理被你屏蔽的玩家", "", "&c左键点击 &8» &7管理黑名单")
                .build());

        inv.setItem(49, new ItemBuilder(Material.OAK_DOOR)
                .name("&f返回服务器大厅")
                .lore("&7点击返回服务器主菜单")
                .build());

        inv.setItem(53, new ItemBuilder(Material.NETHER_STAR)
                .name("&b" + plugin.getDescription().getName())
                .lore("&7版本: &f" + plugin.getDescription().getVersion())
                .build());

        player.openInventory(inv);
    }

    private static void fillBorder(Inventory inv) {
        // 顶栏装饰 (灰色渐变)
        ItemStack header = new ItemBuilder(Material.GRAY_STAINED_GLASS_PANE)
                .name(" ")
                .build();
        for (int i = 0; i < 9; i++) {
            inv.setItem(i, header);
        }
        // 底栏装饰 (黑色)
        ItemStack footer = new ItemBuilder(Material.BLACK_STAINED_GLASS_PANE)
                .name(" ")
                .build();
        for (int i = 45; i < 54; i++) {
            inv.setItem(i, footer);
        }
        // 左右装饰 (黑色)
        for (int i = 9; i < 45; i += 9) {
            inv.setItem(i, footer);
            inv.setItem(i + 8, footer);
        }
    }
}