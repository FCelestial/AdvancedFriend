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
 * 27-slot birthday settings GUI.
 *
 * <p>Layout:</p>
 * <pre>
 *   slot 4  → 当前生日显示 (CLOCK), lore 显示 MM-DD
 *   slot 11 → 设置生日 (WRITABLE_BOOK)
 *   slot 15 → 删除生日 (BARRIER)
 *   slot 18 → 返回主菜单 (ARROW)
 * </pre>
 */
public final class BirthdayGUI {

    private BirthdayGUI() {}

    /**
     * Opens the birthday GUI for the given player.
     *
     * @param player the player
     * @param plugin the plugin instance
     */
    public static void open(Player player, MiragEdgeFriends plugin) {
        UUID viewerUUID = player.getUniqueId();

        plugin.getBirthdayManager().getBirthday(viewerUUID).thenAccept(birthday -> {
            Bukkit.getScheduler().runTask(plugin, () -> {
                Inventory inv = Bukkit.createInventory(
                        new FriendGUIHolder(GuiNavigator.PAGE_BIRTHDAY, viewerUUID),
                        27, ChatUtil.colorize("&0&l✦ &r<gradient:#FF8C00:#FFD700>生日设置</gradient>"));

                // Fill border
                ItemStack filler = new ItemBuilder(Material.BLACK_STAINED_GLASS_PANE)
                        .name(" ")
                        .build();
                for (int i = 0; i < 27; i++) {
                    inv.setItem(i, filler);
                }

                // Current birthday display
                boolean hasBirthday = birthday != null && !birthday.isEmpty();
                inv.setItem(4, new ItemBuilder(hasBirthday ? Material.CLOCK : Material.GRAY_DYE)
                        .name((hasBirthday ? "&e&l" : "&7") + "当前生日")
                        .lore(
                                hasBirthday ? "&7你的生日: &d" + birthday : "&7尚未设置生日",
                                "",
                                hasBirthday ? "&d★ 生日期间会有特殊提示" : "&7格式: &fMM-DD"
                        )
                        .build());

                // Set birthday
                inv.setItem(11, new ItemBuilder(Material.WRITABLE_BOOK)
                        .name("&e&l设置生日")
                        .lore("&7点击后关闭页面，输入:", "&f/friend birthday set MM-DD", "", "&e左键点击 &8» &7设置生日")
                        .glow()
                        .build());

                // Remove birthday (only if set)
                if (hasBirthday) {
                    inv.setItem(15, new ItemBuilder(Material.BARRIER)
                            .name("&c&l删除生日")
                            .lore("&c⚠ 此操作不可撤销！", "", "&c左键点击 &8» &7删除生日")
                            .build());
                } else {
                    inv.setItem(15, new ItemBuilder(Material.GRAY_DYE)
                            .name("&7删除生日")
                            .lore("&7尚未设置生日，无法删除")
                            .build());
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