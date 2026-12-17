package top.miragedge.friends.gui;

import top.miragedge.friends.MiragEdgeFriends;
import top.miragedge.friends.managers.IntimacyManager;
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
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * 27-slot friend detail page showing a friend's information and action buttons.
 *
 * <p>Layout:</p>
 * <pre>
 *   slot 4   → 好友头颅 (lore: 在线状态/亲密度/生日/分组/备注)
 *   slot 11  → 发送消息 (WRITABLE_BOOK)
 *   slot 13  → 传送至好友 (ENDER_PEARL)
 *   slot 15  → 删除好友 (TNT) — shift+click confirmation
 *   slot 20  → 设备注   (NAME_TAG)
 *   slot 22  → 设分组   (BOOK)
 *   slot 24  → 队伍邀请 (BEACON)
 *   slot 18  → 返回好友列表 (ARROW)
 * </pre>
 */
public final class FriendDetailGUI {

    private FriendDetailGUI() {}

    /**
     * Opens the friend detail GUI for a specific friend.
     *
     * @param player     the viewing player
     * @param plugin     the plugin instance
     * @param friendUUID the UUID of the friend to show
     */
    public static void open(Player player, MiragEdgeFriends plugin, UUID friendUUID) {
        UUID viewerUUID = player.getUniqueId();
        String friendName = plugin.getFriendManager().getPlayerName(friendUUID);
        boolean online = Bukkit.getPlayer(friendUUID) != null;

        // Fetch all data asynchronously using composed futures
        CompletableFuture<Void> dataFuture = plugin.getIntimacyManager()
                .getIntimacy(viewerUUID, friendUUID)
                .thenCompose(rawIntimacy -> {
                    int intimacyLevel = plugin.getIntimacyManager().getIntimacyLevel(rawIntimacy);
                    String levelName = plugin.getIntimacyManager().getIntimacyLevelName(intimacyLevel);
                    final int rawIntimacyValue = rawIntimacy;

                    return plugin.getBirthdayManager().getBirthday(friendUUID)
                            .thenCompose(birthday -> {
                                String today = java.time.LocalDate.now()
                                        .format(java.time.format.DateTimeFormatter.ofPattern("MM-dd"));
                                boolean isBirthdayToday = birthday != null && birthday.endsWith(today);
                                String birthdayStr = (birthday != null) ? birthday : "未设置";

                                return plugin.getFriendGroupManager().getFriendGroup(viewerUUID, friendUUID)
                                        .thenCompose(group -> {
                                            String groupStr = (group != null) ? group : "无分组";

                                            return plugin.getFriendGroupManager().getNote(viewerUUID, friendUUID)
                                                                                .thenCompose(note -> {
                                                                                    String noteStr = (note != null && !note.isEmpty()) ? note : "无备注";

                                                                                    // 纪念日（好友配对时间）
                                                                                    return plugin.getDatabase().getFriendSince(viewerUUID, friendUUID)
                                                                                            .thenApply(friendSince -> {
                                                                                                String anniversaryStr = null;
                                                                                                if (friendSince != null && friendSince > 0) {
                                                                                                    anniversaryStr = new SimpleDateFormat("yyyy-MM-dd")
                                                                                                            .format(new Date(friendSince));
                                                                                                }
                                                                                                return anniversaryStr;
                                                                                            })
                                                                                            .thenAccept(anniversaryStr -> {
                                                                                                Bukkit.getScheduler().runTask(plugin, () ->
                                                                                                        buildAndOpen(player, friendUUID, friendName, online,
                                                                                                                levelName, intimacyLevel, rawIntimacyValue,
                                                                                                                birthdayStr, isBirthdayToday,
                                                                                                                groupStr, noteStr, anniversaryStr, plugin));
                                                                                            });
                                                                                });
                                        });
                            });
                });

        dataFuture.exceptionally(ex -> {
            plugin.getLogger().warning("Failed to open friend detail for " + friendName + ": " + ex.getMessage());
            return null;
        });
    }

    private static void buildAndOpen(Player player, UUID friendUUID, String friendName,
                                     boolean online, String levelName, int intimacyLevel,
                                     int rawIntimacy,
                                     String birthdayStr, boolean isBirthdayToday,
                                     String groupStr, String noteStr, String anniversaryStr,
                                     MiragEdgeFriends plugin) {
        Inventory inv = Bukkit.createInventory(
                new FriendDetailHolder(player.getUniqueId(), friendUUID),
                27, ChatUtil.colorize("&0&l✦ &r<gradient:#FF8C00:#FFD700>" + friendName + "</gradient>"));

        // Fill border
        ItemStack filler = new ItemBuilder(Material.BLACK_STAINED_GLASS_PANE)
                .name(" ")
                .build();
        for (int i = 0; i < 27; i++) {
            inv.setItem(i, filler);
        }

        // Friend skull
        List<String> lore = new ArrayList<>();
        lore.add(online ? "&a在线" : "&7离线");
        lore.add("&e亲密度: &f" + levelName + " &7(Lv." + intimacyLevel + ")");
        lore.add("&d生日: &f" + birthdayStr);
        if (isBirthdayToday) {
            lore.add("&d★ 今天生日！");
        }
        lore.add("&2分组: &f" + groupStr);
        lore.add("&6备注: &f" + noteStr);

        // 亲密度进度条 (视觉效果)
        if (intimacyLevel < 10) {
            double progress = plugin.getIntimacyManager().getLevelProgress(rawIntimacy);
            int pct = Math.max(0, Math.min(100, (int) (progress * 100)));
            int bars = pct / 10;
            StringBuilder bar = new StringBuilder("&7亲密度进度: &7[");
            for (int b = 0; b < 10; b++) {
                bar.append(b < bars ? "&a█" : "&8█");
            }
            bar.append("&7] &f").append(pct).append("%");
            lore.add(bar.toString());
        } else {
            lore.add("&6★ 已达到最高亲密度等级！");
        }

        // 位置共享（亲密度>=7 且好友在线时显示）
        if (online && intimacyLevel >= IntimacyManager.LEVEL_LOCATION) {
            Player friendPlayer = Bukkit.getPlayer(friendUUID);
            if (friendPlayer != null) {
                String loc = String.format("&7位置: &f%.0f, %.0f, %.0f &7(%s)",
                        friendPlayer.getLocation().getX(),
                        friendPlayer.getLocation().getY(),
                        friendPlayer.getLocation().getZ(),
                        friendPlayer.getWorld().getName());
                lore.add(loc);
            }
        }

        // 纪念日信息（好友配对日期，如果有）
        if (anniversaryStr != null) {
            lore.add("&d纪念日: &f" + anniversaryStr);
        }

        inv.setItem(4, new ItemBuilder(SkullUtil.createSkull(friendName, friendUUID))
                .name((online ? "&a" : "&7") + friendName)
                .lore(lore)
                .build());

        // Action buttons — 使用统一视觉风格
        // 发送消息 (蓝色/通讯主题)
        inv.setItem(11, new ItemBuilder(Material.WRITABLE_BOOK)
                .name("&b&l发送消息")
                .lore("&7给好友发送私聊消息", "", "&b左键点击 &8» &7输入消息")
                .glow()
                .build());

        // 离线留言按钮 (仅离线且亲密度≥3)
        if (!online && intimacyLevel >= IntimacyManager.LEVEL_OFFLINE_MSG) {
            inv.setItem(12, new ItemBuilder(Material.BOOK)
                    .name("&b&l离线留言")
                    .lore("&7给离线好友留言", "", "&b左键点击 &8» &7打开留言界面")
                    .build());
        }

        // 召唤按钮 (仅在线且亲密度≥5) 或传送至好友
        if (online && intimacyLevel >= IntimacyManager.LEVEL_SUMMON) {
            inv.setItem(13, new ItemBuilder(Material.ENDER_PEARL)
                    .name("&d&l召唤好友")
                    .lore("&7将好友召唤到你身边", "&7需要亲密等级 5", "", "&d左键点击 &8» &7发送召唤请求")
                    .glow()
                    .build());
        } else {
            inv.setItem(13, new ItemBuilder(Material.ENDER_PEARL)
                    .name("&d&l传送至好友")
                    .lore("&7向该好友发起传送请求", "", "&d左键点击 &8» &7传送")
                    .build());
        }

        inv.setItem(15, new ItemBuilder(Material.TNT)
                .name("&c&l删除好友")
                .lore("&c⚠ 此操作不可撤销！", "", "&7Shift + &c点击 &8» &7删除 &f" + friendName)
                .build());

        inv.setItem(20, new ItemBuilder(Material.NAME_TAG)
                .name("&e&l设备注")
                .lore("&7当前: &f" + noteStr, "", "&e左键点击 &8» &7输入新备注")
                .build());

        inv.setItem(22, new ItemBuilder(Material.BOOK)
                .name("&e&l设分组")
                .lore("&7当前: &f" + groupStr, "", "&e左键点击 &8» &7输入分组名称")
                .build());

        inv.setItem(24, new ItemBuilder(Material.BEACON)
                .name("&6&l队伍邀请")
                .lore("&7向 &f" + friendName + " &7发送队伍邀请", "", "&6左键点击 &8» &7邀请")
                .build());

        // Back button
        inv.setItem(18, new ItemBuilder(Material.ARROW)
                .name("&f返回好友列表")
                .lore("&7左键点击 &8» &7返回好友列表")
                .build());

        player.openInventory(inv);
    }

    /**
     * Holder for the friend detail GUI.
     */
    public static class FriendDetailHolder extends FriendGUIHolder {
        private final UUID friendUUID;

        public FriendDetailHolder(UUID viewerUUID, UUID friendUUID) {
            super(GuiNavigator.PAGE_FRIEND_DETAIL, viewerUUID);
            this.friendUUID = friendUUID;
        }

        public UUID getFriendUUID() { return friendUUID; }
    }
}