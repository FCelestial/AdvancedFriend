package top.miragedge.friends.gui;

import top.miragedge.friends.MiragEdgeFriends;
import top.miragedge.friends.model.OfflineMessage;
import top.miragedge.friends.utils.ChatUtil;
import top.miragedge.friends.utils.ItemBuilder;
import top.miragedge.friends.utils.SkullUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * 54-slot paginated offline-message list GUI.
 *
 * <p>Layout (54-slot):</p>
 * <pre>
 *   slot 9-44  → 留言头颅 (每页最多36条)
 *   slot 45    → 返回主菜单 (ARROW)
 *   slot 48    → 上一页
 *   slot 49    → 页数信息 (NETHER_STAR)
 *   slot 50    → 下一页
 * </pre>
 *
 * <p>每条留言使用发送者的头颅作为图标，lore 显示发送时间与内容预览。
 * 未读留言的名字与内容为白色，已读为灰色。</p>
 */
public final class OfflineMessagesGUI {

    private static final int MESSAGES_PER_PAGE = 36;

    private OfflineMessagesGUI() {}

    /**
     * Opens the offline messages GUI for the given player.
     *
     * @param player the player
     * @param plugin the plugin instance
     * @param page   the page number (0-based)
     */
    public static void open(Player player, MiragEdgeFriends plugin, int page) {
        UUID viewerUUID = player.getUniqueId();

        ChatUtil.playSound(player, plugin.getConfig().getString("sounds.gui-open", "ITEM_BOOK_PAGE_TURN"));

        plugin.getOfflineMessageManager().getMessages(viewerUUID).thenAccept(rawMessages -> {
            List<OfflineMessage> messages = (rawMessages != null) ? rawMessages : new ArrayList<>();
            // Sort so unread messages come first, then newest first
            messages.sort((a, b) -> {
                if (a.isRead() != b.isRead()) return a.isRead() ? 1 : -1;
                return Long.compare(b.getSentAt(), a.getSentAt());
            });

            Player p = Bukkit.getPlayer(viewerUUID);
            if (p != null && p.isOnline()) {
                Bukkit.getScheduler().runTask(plugin, () ->
                        buildAndOpen(p, messages, page, plugin));
            }
        }).exceptionally(ex -> {
            plugin.getLogger().warning("Failed to load offline messages for " + player.getName() + ": " + ex.getMessage());
            return null;
        });
    }

    private static void buildAndOpen(Player player, List<OfflineMessage> messages, int page,
                                     MiragEdgeFriends plugin) {
        int totalPages = messages.isEmpty() ? 1 : (int) Math.ceil((double) messages.size() / MESSAGES_PER_PAGE);
        page = Math.max(0, Math.min(page, totalPages - 1));

        int unread = 0;
        for (OfflineMessage m : messages) {
            if (!m.isRead()) unread++;
        }

        Inventory inv = Bukkit.createInventory(
                new OfflineMessagesHolder(player.getUniqueId(), page, messages),
                54, ChatUtil.colorize("&0&l✦ &r<gradient:#FF8C00:#FFD700>离线留言</gradient> &8(" + (page + 1) + "/" + totalPages + ")"));

        // Fill border
        ItemStack filler = new ItemBuilder(Material.BLACK_STAINED_GLASS_PANE)
                .name(" ")
                .build();
        for (int i = 0; i < 54; i++) {
            inv.setItem(i, filler);
        }

        // Fill message heads in slots 9-44
        int start = page * MESSAGES_PER_PAGE;
        int end = Math.min(start + MESSAGES_PER_PAGE, messages.size());
        for (int i = start; i < end; i++) {
            OfflineMessage msg = messages.get(i);
            int slot = 9 + (i - start);
            inv.setItem(slot, buildMessageItem(msg, plugin));
        }

        // Back button
        inv.setItem(45, new ItemBuilder(Material.ARROW)
                .name("&f返回主菜单")
                .lore("&7点击返回好友主菜单")
                .build());

        if (page > 0) {
            inv.setItem(48, new ItemBuilder(Material.ARROW)
                    .name("&a« 上一页")
                    .lore("&7第 &f" + (page) + " &7页 / 共 &f" + totalPages + " &7页")
                    .build());
        }

        inv.setItem(49, new ItemBuilder(Material.NETHER_STAR)
                .name("&b离线留言")
                .lore(
                        "&7第 &f" + (page + 1) + " &7页 / 共 &f" + totalPages + " &7页",
                        "&7共 &f" + messages.size() + " &7条留言",
                        "&e未读: &f" + unread
                )
                .build());

        if (page < totalPages - 1) {
            inv.setItem(50, new ItemBuilder(Material.ARROW)
                    .name("&a下一页 »")
                    .lore("&7第 &f" + (page + 2) + " &7页 / 共 &f" + totalPages + " &7页")
                    .build());
        }

        player.openInventory(inv);
    }

    private static ItemStack buildMessageItem(OfflineMessage msg, MiragEdgeFriends plugin) {
        UUID senderUUID = msg.getFromUuid();
        String senderName = plugin.getFriendManager().getPlayerName(senderUUID);
        if (senderName == null || senderName.isEmpty()) senderName = "Unknown";

        String time = new SimpleDateFormat("yyyy-MM-dd HH:mm")
                .format(new Date(msg.getSentAt()));

        String content = msg.getMessage();
        if (content == null) content = "";
        if (content.length() > 30) content = content.substring(0, 30) + "...";

        boolean read = msg.isRead();

        // 未读：彩色名字 + 发光效果；已读：灰色
        String nameColor = read ? "&7" : "&a&l";
        String contentColor = read ? "&7" : "&f";

        List<String> lore = new ArrayList<>();
        if (read) {
            lore.add("&7✓ 已读");
        } else {
            lore.add("&c★ 未读");
        }
        lore.add("&e时间: &f" + time);
        lore.add("&b内容: " + contentColor + content);
        lore.add("");
        lore.add("&7左键点击 &8» &a标记已读");
        lore.add("&7右键点击 &8» &c删除留言");
        lore.add("&7Shift+左键 &8» &f查看完整内容");

        ItemBuilder builder = new ItemBuilder(SkullUtil.createSkull(senderName, senderUUID))
                .name(nameColor + senderName)
                .lore(lore);
        if (!read) {
            builder.glow();
        }
        return builder.build();
    }

    /**
     * Holder for the offline messages GUI.
     */
    public static class OfflineMessagesHolder extends FriendGUIHolder {
        private final int page;
        private final List<OfflineMessage> messages;

        public OfflineMessagesHolder(UUID viewerUUID, int page, List<OfflineMessage> messages) {
            super(GuiNavigator.PAGE_OFFLINE_MESSAGES, viewerUUID);
            this.page = page;
            this.messages = messages;
        }

        public int getPage() { return page; }
        public List<OfflineMessage> getMessages() { return messages; }
    }
}