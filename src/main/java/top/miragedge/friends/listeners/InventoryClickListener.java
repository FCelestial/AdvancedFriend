package top.miragedge.friends.listeners;

import top.miragedge.friends.MiragEdgeFriends;
import top.miragedge.friends.gui.*;
import top.miragedge.friends.managers.GUIManager;
import top.miragedge.friends.utils.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.List;
import java.util.UUID;

/**
 * Handles click interactions in all MiragEdgeFriends GUI inventories.
 *
 * <p>Dispatches clicks to the appropriate handler based on the
 * {@link FriendGUIHolder#getPageId()} value.</p>
 */
public class InventoryClickListener implements Listener {

    private final MiragEdgeFriends plugin;

    public InventoryClickListener(MiragEdgeFriends plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;

        Inventory inv = event.getInventory();
        InventoryHolder holder = inv.getHolder();

        if (holder instanceof FriendGUIHolder guiHolder) {
            // Cancel ALL clicks in our GUI to prevent item stealing
            event.setCancelled(true);

            ItemStack clicked = event.getCurrentItem();
            if (clicked == null || clicked.getType() == Material.AIR) return;

            int slot = event.getRawSlot();
            // Only process clicks within the actual inventory bounds
            if (slot < 0 || slot >= inv.getSize()) return;

            ChatUtil.playSound(player, plugin.getConfig().getString("sounds.gui-click", "UI_BUTTON_CLICK"));

            // Dispatch based on page ID
            switch (guiHolder.getPageId()) {
                case GuiNavigator.PAGE_MAIN -> handleMainMenuClick(player, slot, plugin);
                case GuiNavigator.PAGE_FRIEND_LIST -> {
                    if (guiHolder instanceof FriendListGUI.FriendListHolder flHolder) {
                        handleFriendListClick(player, slot, inv, flHolder, plugin);
                    } else {
                        plugin.getLogger().warning("Expected FriendListHolder but got " + guiHolder.getClass().getSimpleName());
                    }
                }
                case GuiNavigator.PAGE_FRIEND_DETAIL -> {
                    if (guiHolder instanceof FriendDetailGUI.FriendDetailHolder fdHolder) {
                        handleFriendDetailClick(player, slot, event.getClick(), fdHolder, plugin);
                    } else {
                        plugin.getLogger().warning("Expected FriendDetailHolder but got " + guiHolder.getClass().getSimpleName());
                    }
                }
                case GuiNavigator.PAGE_REQUESTS -> handleRequestListClick(player, slot, clicked, event.getClick(), plugin);
                case GuiNavigator.PAGE_SETTINGS -> handleSettingsClick(player, slot, plugin);
                case GuiNavigator.PAGE_BIRTHDAY -> handleBirthdayClick(player, slot, plugin);
                case GuiNavigator.PAGE_GROUPS -> handleGroupManageClick(player, slot, clicked, plugin);
                case GuiNavigator.PAGE_BLACKLIST -> handleBlacklistClick(player, slot, clicked, plugin);
                case GuiNavigator.PAGE_ADD_FRIEND -> handleAddFriendClick(player, slot, plugin);
                case GuiNavigator.PAGE_OFFLINE_MESSAGES -> {
                    if (guiHolder instanceof OfflineMessagesGUI.OfflineMessagesHolder omHolder) {
                        handleOfflineMessagesClick(player, slot, event.getClick(), omHolder, plugin);
                    } else {
                        plugin.getLogger().warning("Expected OfflineMessagesHolder but got " + guiHolder.getClass().getSimpleName());
                    }
                }
                case GuiNavigator.PAGE_SUMMON_CONFIRM -> {
                    if (guiHolder instanceof SummonConfirmGUI.SummonConfirmHolder scHolder) {
                        handleSummonConfirmClick(player, slot, scHolder, plugin);
                    } else {
                        plugin.getLogger().warning("Expected SummonConfirmHolder but got " + guiHolder.getClass().getSimpleName());
                    }
                }
                default -> { /* unknown page, ignore */ }
            }
            return;
        }

        // Legacy support: old GUIManager.FriendsHolder
        if (holder instanceof GUIManager.FriendsHolder friendsHolder) {
            handleLegacyClick(event, player, inv, friendsHolder);
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        // Note: navigation stack is NOT cleared here — it's preserved for back navigation.
        // The stack is cleared on player quit (PlayerJoinListener.onQuit) and when
        // the player clicks "return to server lobby" via the main menu.
        if (holder instanceof GUIManager.FriendsHolder) {
            plugin.getGuiManager().removePlayer(event.getPlayer().getUniqueId());
        }
    }

    // ---------------------------------------------------------------
    // Main Menu handlers
    // ---------------------------------------------------------------

    private void handleMainMenuClick(Player player, int slot, MiragEdgeFriends plugin) {
        switch (slot) {
            case 8 -> OfflineMessagesGUI.open(player, plugin, 0);
            case 10 -> FriendListGUI.open(player, plugin, 0);
            case 12 -> AddFriendGUI.open(player, plugin);
            case 14 -> RequestListGUI.open(player, plugin);
            case 16 -> SettingsGUI.open(player, plugin);
            case 28 -> BirthdayGUI.open(player, plugin);
            case 30 -> GroupManageGUI.open(player, plugin);
            case 32 -> BlacklistGUI.open(player, plugin);
            case 49 -> {
                // Return to main server menu
                player.closeInventory();
                player.performCommand("menu");
            }
            default -> { /* decorative filler, ignore */ }
        }
    }

    // ---------------------------------------------------------------
    // Friend List handlers
    // ---------------------------------------------------------------

    private void handleFriendListClick(Player player, int slot, Inventory inv,
                                       FriendListGUI.FriendListHolder holder,
                                       MiragEdgeFriends plugin) {
        int size = inv.getSize();

        // Back button (slot 45)
        if (slot == 45) {
            MainMenuGUI.open(player, plugin);
            return;
        }

        // Group filter bar (top 9 slots)
        if (slot < 9) {
            handleGroupFilterClick(player, slot, holder, plugin);
            return;
        }

        // Bottom navigation row
        int prevSlot = plugin.getConfig().getInt("gui.prev-page-slot", 48);
        int nextSlot = plugin.getConfig().getInt("gui.next-page-slot", 50);

        if (slot >= size - 9) {
            if (slot == prevSlot && holder.getPage() > 0) {
                FriendListGUI.open(player, plugin, holder.getPage() - 1, holder.getCurrentGroup());
            } else if (slot == nextSlot) {
                FriendListGUI.open(player, plugin, holder.getPage() + 1, holder.getCurrentGroup());
            }
            return;
        }

        // Friend head clicked -> open detail
        UUID friendUUID = resolveClickedFriend(holder, slot);
        if (friendUUID == null) return;

        FriendDetailGUI.open(player, plugin, friendUUID);
    }

    private void handleGroupFilterClick(Player player, int slot,
                                        FriendListGUI.FriendListHolder holder,
                                        MiragEdgeFriends plugin) {
        List<String> groupNames = holder.getGroupNames();
        if (groupNames == null || groupNames.isEmpty()) return;

        if (slot == 0) {
            FriendListGUI.open(player, plugin, 0, FriendListGUI.GROUP_ALL);
            return;
        }

        int groupIndex = slot - 1;
        if (groupIndex >= 0 && groupIndex < groupNames.size()) {
            FriendListGUI.open(player, plugin, 0, groupNames.get(groupIndex));
        }
    }

    private UUID resolveClickedFriend(FriendListGUI.FriendListHolder holder, int slot) {
        // Data area always starts at slot 9 (top row is filter bar or border)
        final int dataStart = 9;

        int friendsPerPage = plugin.getConfig().getInt("gui.friends-per-page", 45);
        int dataSlots = plugin.getConfig().getInt("gui.size", 54) - 18;
        friendsPerPage = Math.min(friendsPerPage, dataSlots);

        int page = holder.getPage();
        int index = page * friendsPerPage + (slot - dataStart);

        var friends = holder.getFriends();
        if (index < 0 || index >= friends.size()) return null;

        return friends.get(index);
    }

    // ---------------------------------------------------------------
    // Friend Detail handlers
    // ---------------------------------------------------------------

    private void handleFriendDetailClick(Player player, int slot, ClickType clickType,
                                         FriendDetailGUI.FriendDetailHolder holder,
                                         MiragEdgeFriends plugin) {
        UUID friendUUID = holder.getFriendUUID();
        String friendName = plugin.getFriendManager().getPlayerName(friendUUID);

        switch (slot) {
            case 11 -> {
                // Send message
                player.closeInventory();
                ChatUtil.sendPrefixed(player, "&7输入 &e/fmsg " + friendName + " <消息> &7来发送消息。");
            }
            case 12 -> {
                // Offline message
                player.closeInventory();
                player.performCommand("friend msg " + friendName + " <留言>");
                ChatUtil.sendPrefixed(player, "&7输入 &e/fmsg " + friendName + " <留言> &7来发送离线留言。");
            }
            case 13 -> {
                // Summon request (intimacy >= 5) or teleport to friend
                if (Bukkit.getPlayer(friendUUID) != null) {
                    // Use summon manager
                    plugin.getSummonManager().sendSummonRequest(player, Bukkit.getPlayer(friendUUID));
                } else {
                    player.closeInventory();
                    player.performCommand("tpa " + friendName);
                }
                player.closeInventory();
            }
            case 15 -> {
                // Delete friend — requires Shift+click to prevent accidental deletion
                if (!clickType.isShiftClick()) {
                    ChatUtil.sendPrefixed(player, "&c请按住 Shift 并点击以删除好友。");
                    return;
                }
                player.closeInventory();
                player.performCommand("friend remove " + friendName);
            }
            case 20 -> {
                // Set note
                player.closeInventory();
                ChatUtil.sendPrefixed(player, "&7输入 &e/friend note " + friendName + " <备注> &7来设置备注。");
            }
            case 22 -> {
                // Set group
                player.closeInventory();
                ChatUtil.sendPrefixed(player, "&7输入 &e/friend group set " + friendName + " <分组名称> &7来设置分组。");
            }
            case 24 -> {
                // Party invite
                player.closeInventory();
                Bukkit.getScheduler().runTask(plugin, () ->
                        new top.miragedge.friends.commands.PartySubCommand(plugin)
                                .handle(player, new String[]{"party", "invite", friendName})
                );
            }
            case 18 -> {
                // Back to friend list
                FriendListGUI.open(player, plugin, 0);
            }
            default -> { /* decorative filler, ignore */ }
        }
    }

    // ---------------------------------------------------------------
    // Request List handlers
    // ---------------------------------------------------------------

    private void handleRequestListClick(Player player, int slot, ItemStack clicked,
                                        ClickType clickType, MiragEdgeFriends plugin) {
        // Back button (slot 45)
        if (slot == 45) {
            MainMenuGUI.open(player, plugin);
            return;
        }

        // Clicked on a skull -> accept/deny
        if (clicked.getType() == Material.PLAYER_HEAD && clicked.getItemMeta() != null
                && clicked.getItemMeta() instanceof SkullMeta skullMeta) {
            if (skullMeta.getOwningPlayer() == null) return;

            UUID senderUUID = skullMeta.getOwningPlayer().getUniqueId();
            String senderName = plugin.getFriendManager().getPlayerName(senderUUID);

            if (clickType == ClickType.LEFT) {
                // Accept
                player.closeInventory();
                player.performCommand("friend accept " + senderName);
            } else if (clickType == ClickType.RIGHT) {
                // Deny
                player.closeInventory();
                player.performCommand("friend deny " + senderName);
            }
        }
    }

    // ---------------------------------------------------------------
    // Settings handlers
    // ---------------------------------------------------------------

    private void handleSettingsClick(Player player, int slot, MiragEdgeFriends plugin) {
        UUID viewerUUID = player.getUniqueId();

        // Back button
        if (slot == 18) {
            MainMenuGUI.open(player, plugin);
            return;
        }

        // Toggle settings
        switch (slot) {
            case 10 -> {
                plugin.getSettingsManager().toggleSetting(viewerUUID, "requests");
                String status = plugin.getSettingsManager().getSetting(viewerUUID, "requests") ? "开启" : "关闭";
                ChatUtil.sendPrefixed(player, "&7好友请求已" + status);
                SettingsGUI.open(player, plugin);
            }
            case 12 -> {
                plugin.getSettingsManager().toggleSetting(viewerUUID, "joinmessages");
                String status = plugin.getSettingsManager().getSetting(viewerUUID, "joinmessages") ? "开启" : "关闭";
                ChatUtil.sendPrefixed(player, "&7上线通知已" + status);
                SettingsGUI.open(player, plugin);
            }
            case 14 -> {
                plugin.getSettingsManager().toggleSetting(viewerUUID, "location");
                String status = plugin.getSettingsManager().getSetting(viewerUUID, "location") ? "开启" : "关闭";
                ChatUtil.sendPrefixed(player, "&7位置共享已" + status);
                SettingsGUI.open(player, plugin);
            }
            case 16 -> {
                plugin.getSettingsManager().toggleSetting(viewerUUID, "party");
                String status = plugin.getSettingsManager().getSetting(viewerUUID, "party") ? "开启" : "关闭";
                ChatUtil.sendPrefixed(player, "&7队伍邀请已" + status);
                SettingsGUI.open(player, plugin);
            }
            default -> { /* decorative filler, ignore */ }
        }
    }

    // ---------------------------------------------------------------
    // Birthday handlers
    // ---------------------------------------------------------------

    private void handleBirthdayClick(Player player, int slot, MiragEdgeFriends plugin) {
        switch (slot) {
            case 11 -> {
                // Set birthday
                player.closeInventory();
                ChatUtil.sendPrefixed(player, "&7输入 &e/friend birthday set MM-DD &7来设置生日。");
            }
            case 15 -> {
                // Remove birthday
                plugin.getBirthdayManager().removeBirthday(player.getUniqueId());
                ChatUtil.sendPrefixed(player, "&c生日已删除。");
                player.closeInventory();
            }
            case 18 -> {
                // Back to main menu
                MainMenuGUI.open(player, plugin);
            }
            default -> { /* decorative filler, ignore */ }
        }
    }

    // ---------------------------------------------------------------
    // Group Manage handlers
    // ---------------------------------------------------------------

    private void handleGroupManageClick(Player player, int slot, ItemStack clicked,
                                        MiragEdgeFriends plugin) {
        switch (slot) {
            case 4 -> {
                // Create new group
                player.closeInventory();
                ChatUtil.sendPrefixed(player, "&7输入 &e/friend group create <名称> &7来创建新分组。");
            }
            case 18 -> {
                // Back to main menu
                MainMenuGUI.open(player, plugin);
            }
            default -> {
                // Clicked on a group (BOOK) -> show group members
                if (clicked.getType() == Material.BOOK && clicked.getItemMeta() != null) {
                    String displayName = clicked.getItemMeta().getDisplayName();
                    // Strip color codes
                    String groupName = ChatUtil.colorize("&f" + displayName).replaceAll("§.", "").trim();
                    if (groupName.isEmpty()) return;
                    // Open friend list filtered by this group
                    FriendListGUI.open(player, plugin, 0, groupName);
                }
            }
        }
    }

    // ---------------------------------------------------------------
    // Blacklist handlers
    // ---------------------------------------------------------------

    private void handleBlacklistClick(Player player, int slot, ItemStack clicked,
                                      MiragEdgeFriends plugin) {
        switch (slot) {
            case 4 -> {
                // Add to blacklist
                player.closeInventory();
                ChatUtil.sendPrefixed(player, "&7输入 &e/friend blacklist add <玩家名> &7来添加黑名单。");
            }
            case 18 -> {
                // Back to main menu
                MainMenuGUI.open(player, plugin);
            }
            default -> {
                // Right-click on a head -> remove from blacklist
                if (clicked.getType() == Material.PLAYER_HEAD && clicked.getItemMeta() != null
                        && clicked.getItemMeta() instanceof SkullMeta skullMeta) {
                    if (skullMeta.getOwningPlayer() != null) {
                        UUID blockedUUID = skullMeta.getOwningPlayer().getUniqueId();
                        plugin.getBlacklistManager().unblockPlayer(player.getUniqueId(), blockedUUID);
                        String blockedName = plugin.getFriendManager().getPlayerName(blockedUUID);
                        ChatUtil.sendPrefixed(player, "&a已将 &e" + blockedName + " &a移出黑名单。");
                        // Reopen blacklist GUI
                        BlacklistGUI.open(player, plugin);
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------
    // Add Friend handlers
    // ---------------------------------------------------------------

    private void handleAddFriendClick(Player player, int slot, MiragEdgeFriends plugin) {
        switch (slot) {
            case 13 -> {
                // Add friend
                player.closeInventory();
                ChatUtil.sendPrefixed(player, "&7输入 &e/friend add <玩家名> &7来添加好友。");
            }
            case 18 -> {
                // Back to main menu
                MainMenuGUI.open(player, plugin);
            }
            default -> { /* decorative filler, ignore */ }
        }
    }

    // ---------------------------------------------------------------
    // Offline Messages handlers
    // ---------------------------------------------------------------

    private void handleOfflineMessagesClick(Player player, int slot, ClickType clickType,
                                            OfflineMessagesGUI.OfflineMessagesHolder holder,
                                            MiragEdgeFriends plugin) {
        // Back button
        if (slot == 45) {
            MainMenuGUI.open(player, plugin);
            return;
        }

        // Pagination
        int prevSlot = 48;
        int nextSlot = 50;
        if (slot == prevSlot && holder.getPage() > 0) {
            OfflineMessagesGUI.open(player, plugin, holder.getPage() - 1);
            return;
        }
        if (slot == nextSlot) {
            OfflineMessagesGUI.open(player, plugin, holder.getPage() + 1);
            return;
        }

        // Message head clicked (slots 9-44)
        if (slot >= 9 && slot <= 44) {
            int index = holder.getPage() * 36 + (slot - 9);
            var messages = holder.getMessages();
            if (index < 0 || index >= messages.size()) return;

            var msg = messages.get(index);
            long msgId = msg.getId();

            if (clickType == ClickType.LEFT) {
                // Mark as read
                plugin.getOfflineMessageManager().markRead(msgId).thenRun(() -> {
                    Bukkit.getScheduler().runTask(plugin, () ->
                            OfflineMessagesGUI.open(player, plugin, holder.getPage()));
                });
            } else if (clickType == ClickType.SHIFT_LEFT) {
                // View full content
                player.closeInventory();
                String senderName = plugin.getFriendManager().getPlayerName(msg.getFromUuid());
                java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
                String time = sdf.format(new java.util.Date(msg.getSentAt()));
                ChatUtil.sendPrefixed(player, "&8----- &b离线留言 &8-----");
                ChatUtil.sendPrefixed(player, "&e来自: &f" + senderName);
                ChatUtil.sendPrefixed(player, "&e时间: &f" + time);
                ChatUtil.sendPrefixed(player, "&e内容: &f" + msg.getMessage());
                ChatUtil.sendPrefixed(player, "&8---------------------");
            } else if (clickType == ClickType.RIGHT) {
                // Delete message
                plugin.getOfflineMessageManager().deleteMessage(msgId).thenRun(() -> {
                    Bukkit.getScheduler().runTask(plugin, () ->
                            OfflineMessagesGUI.open(player, plugin, holder.getPage()));
                });
            }
        }
    }

    // ---------------------------------------------------------------
    // Summon Confirm handlers
    // ---------------------------------------------------------------

    private void handleSummonConfirmClick(Player player, int slot,
                                          SummonConfirmGUI.SummonConfirmHolder holder,
                                          MiragEdgeFriends plugin) {
        UUID summonerUUID = holder.getSummonerUUID();

        if (slot == 13) {
            // Accept summon
            player.closeInventory();
            Player summoner = Bukkit.getPlayer(summonerUUID);
            if (summoner != null && summoner.isOnline()) {
                plugin.getSummonManager().acceptSummon(player);
            } else {
                ChatUtil.sendPrefixed(player, "&c发起召唤的玩家已离线。");
            }
        } else if (slot == 22) {
            // Decline summon
            player.closeInventory();
            Player summoner = Bukkit.getPlayer(summonerUUID);
            if (summoner != null && summoner.isOnline()) {
                plugin.getSummonManager().declineSummon(player);
            } else {
                ChatUtil.sendPrefixed(player, "&c已拒绝召唤请求。");
            }
        }
    }

    // ---------------------------------------------------------------
    // Legacy support (old GUIManager.FriendsHolder)
    // ---------------------------------------------------------------

    private void handleLegacyClick(InventoryClickEvent event, Player player,
                                   Inventory inv, GUIManager.FriendsHolder friendsHolder) {
        event.setCancelled(true);

        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType() == Material.AIR) return;

        int slot = event.getRawSlot();
        int size = inv.getSize();

        // Group filter bar
        if (slot < 9) {
            handleLegacyGroupFilter(player, slot, friendsHolder);
            return;
        }

        // Bottom navigation
        int prevSlot = plugin.getConfig().getInt("gui.prev-page-slot", 48);
        int nextSlot = plugin.getConfig().getInt("gui.next-page-slot", 50);

        if (slot >= size - 9) {
            if (slot == prevSlot && friendsHolder.getPage() > 0) {
                plugin.getGuiManager().openGUI(player, friendsHolder.getPage() - 1);
            } else if (slot == nextSlot) {
                plugin.getGuiManager().openGUI(player, friendsHolder.getPage() + 1);
            }
            return;
        }

        // Friend head
        UUID friendUUID = resolveLegacyFriend(friendsHolder, slot);
        if (friendUUID == null) return;

        String friendName = plugin.getFriendManager().getPlayerName(friendUUID);
        ClickType clickType = event.getClick();

        switch (clickType) {
            case LEFT -> {
                player.closeInventory();
                ChatUtil.sendPrefixed(player, "&7输入 &e/fmsg " + friendName + " <消息> &7来发送消息。");
            }
            case RIGHT -> {
                player.closeInventory();
                player.performCommand("tpa " + friendName);
            }
            case SHIFT_LEFT, SHIFT_RIGHT -> {
                player.closeInventory();
                player.performCommand("friend remove " + friendName);
            }
            case MIDDLE -> {
                player.closeInventory();
                Bukkit.getScheduler().runTask(plugin, () ->
                        new top.miragedge.friends.commands.PartySubCommand(plugin)
                                .handle(player, new String[]{"party", "invite", friendName})
                );
            }
            default -> { /* ignore */ }
        }
    }

    private void handleLegacyGroupFilter(Player player, int slot,
                                         GUIManager.FriendsHolder holder) {
        List<String> groupNames = holder.getGroupNames();
        if (groupNames == null || groupNames.isEmpty()) return;

        if (slot == 0) {
            plugin.getGuiManager().openGUI(player, 0, GUIManager.GROUP_ALL);
            return;
        }

        int groupIndex = slot - 1;
        if (groupIndex >= 0 && groupIndex < groupNames.size()) {
            plugin.getGuiManager().openGUI(player, 0, groupNames.get(groupIndex));
        }
    }

    private UUID resolveLegacyFriend(GUIManager.FriendsHolder holder, int slot) {
        // Data area always starts at slot 9 (matches modern FriendListGUI layout)
        final int dataStart = 9;

        int friendsPerPage = plugin.getConfig().getInt("gui.friends-per-page", 45);
        int dataSlots = plugin.getConfig().getInt("gui.size", 54) - 18;
        friendsPerPage = Math.min(friendsPerPage, dataSlots);

        int page = holder.getPage();
        int index = page * friendsPerPage + (slot - dataStart);

        var friends = holder.getFriends();
        if (index < 0 || index >= friends.size()) return null;

        return friends.get(index);
    }
}