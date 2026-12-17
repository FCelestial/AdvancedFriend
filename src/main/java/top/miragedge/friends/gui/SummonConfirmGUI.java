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

import java.util.UUID;

/**
 * 27-slot summon confirmation GUI.
 *
 * <p>Layout:</p>
 * <pre>
 *   slot 4   → 好友头颅（召唤者）
 *   slot 13  → 确认召唤 (GREEN_WOOL)
 *   slot 22  → 取消     (RED_WOOL)
 * </pre>
 */
public final class SummonConfirmGUI {

    private SummonConfirmGUI() {}

    /**
     * Opens the summon confirmation GUI for the target player.
     *
     * @param player       the target player (who will be summoned)
     * @param plugin       the plugin instance
     * @param summonerUUID UUID of the player who initiated the summon
     */
    public static void open(Player player, MiragEdgeFriends plugin, UUID summonerUUID) {
        String summonerName = plugin.getFriendManager().getPlayerName(summonerUUID);
        if (summonerName == null || summonerName.isEmpty()) summonerName = "Unknown";

        Inventory inv = Bukkit.createInventory(
                new SummonConfirmHolder(player.getUniqueId(), summonerUUID),
                27, ChatUtil.colorize("&0&l✦ &r<gradient:#FF8C00:#FFD700>召唤确认</gradient>"));

        // Fill border
        ItemStack filler = new ItemBuilder(Material.BLACK_STAINED_GLASS_PANE)
                .name(" ")
                .build();
        for (int i = 0; i < 27; i++) {
            inv.setItem(i, filler);
        }

        // Summoner skull
        inv.setItem(4, new ItemBuilder(SkullUtil.createSkull(summonerName, summonerUUID))
                .name("&e" + summonerName)
                .lore("&7请求召唤你到 TA 身边", "&7是否接受？")
                .build());

        // Confirm summon — 绿色高亮
        inv.setItem(13, new ItemBuilder(Material.GREEN_WOOL)
                .name("&a&l✔ 确认传送")
                .lore("&7接受召唤，传送到 &e" + summonerName + " &7身边", "", "&a左键点击 &8» &7确认传送")
                .glow()
                .build());

        // Cancel — 红色警告
        inv.setItem(22, new ItemBuilder(Material.RED_WOOL)
                .name("&c&l✘ 拒绝传送")
                .lore("&7拒绝 &e" + summonerName + " &7的召唤请求", "", "&c左键点击 &8» &7拒绝")
                .build());

        player.openInventory(inv);
    }

    /**
     * Holder for the summon confirm GUI.
     */
    public static class SummonConfirmHolder extends FriendGUIHolder {
        private final UUID summonerUUID;

        public SummonConfirmHolder(UUID viewerUUID, UUID summonerUUID) {
            super(GuiNavigator.PAGE_SUMMON_CONFIRM, viewerUUID);
            this.summonerUUID = summonerUUID;
        }

        public UUID getSummonerUUID() { return summonerUUID; }
    }
}