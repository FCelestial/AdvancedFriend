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
 * 27-slot settings GUI with toggle switches for friend-related features.
 *
 * <p>Layout:</p>
 * <pre>
 *   slot 10 → 好友请求  (toggle)
 *   slot 12 → 上线通知  (toggle)
 *   slot 14 → 位置共享  (toggle)
 *   slot 16 → 队伍邀请  (toggle)
 *   slot 18 → 返回主菜单 (ARROW)
 * </pre>
 */
public final class SettingsGUI {

    private SettingsGUI() {}

    /**
     * Opens the settings GUI for the given player.
     *
     * @param player the player
     * @param plugin the plugin instance
     */
    public static void open(Player player, MiragEdgeFriends plugin) {
        UUID viewerUUID = player.getUniqueId();

        boolean requests   = plugin.getSettingsManager().getSetting(viewerUUID, "requests");
        boolean joinMsg    = plugin.getSettingsManager().getSetting(viewerUUID, "joinmessages");
        boolean location   = plugin.getSettingsManager().getSetting(viewerUUID, "location");
        boolean party      = plugin.getSettingsManager().getSetting(viewerUUID, "party");

        Inventory inv = Bukkit.createInventory(
                new FriendGUIHolder(GuiNavigator.PAGE_SETTINGS, viewerUUID),
                27, ChatUtil.colorize("&0&l✦ &r<gradient:#FF8C00:#FFD700>设置</gradient>"));

        // Fill border
        ItemStack filler = new ItemBuilder(Material.BLACK_STAINED_GLASS_PANE)
                .name(" ")
                .build();
        for (int i = 0; i < 27; i++) {
            inv.setItem(i, filler);
        }

        // Toggle buttons — symmetric row (slots 10,12,14,16)
        inv.setItem(10, buildToggleItem("好友请求", requests,
                "是否接收好友请求",
                "关闭后将无法收到好友请求"));
        inv.setItem(12, buildToggleItem("上线通知", joinMsg,
                "好友上线时是否通知你",
                "关闭后将看不到好友上线提示"));
        inv.setItem(14, buildToggleItem("位置共享", location,
                "好友可查看你的位置（需要亲密度 7）",
                "关闭后好友无法查看你的位置"));
        inv.setItem(16, buildToggleItem("队伍邀请", party,
                "是否接收队伍邀请",
                "关闭后将无法收到队伍邀请"));

        // Back button
        inv.setItem(18, new ItemBuilder(Material.ARROW)
                .name("&f返回主菜单")
                .lore("&7左键点击 &8» &7返回好友主菜单")
                .build());

        player.openInventory(inv);
    }

    private static ItemStack buildToggleItem(String name, boolean enabled,
                                             String desc, String disabledDesc) {
        Material mat = enabled ? Material.LIME_WOOL : Material.RED_WOOL;
        String status = enabled ? "&a&l已开启" : "&c&l已关闭";
        ItemBuilder builder = new ItemBuilder(mat)
                .name((enabled ? "&a" : "&c") + name)
                .lore(
                        "&7状态: " + status,
                        "",
                        "&7" + (enabled ? desc : disabledDesc),
                        "",
                        "&7左键点击 &8» &7" + (enabled ? "关闭" : "开启")
                );
        if (enabled) {
            builder.glow();
        }
        return builder.build();
    }
}