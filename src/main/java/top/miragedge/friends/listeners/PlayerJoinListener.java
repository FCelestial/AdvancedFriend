package top.miragedge.friends.listeners;

import top.miragedge.friends.MiragEdgeFriends;
import top.miragedge.friends.managers.SettingsManager;
import top.miragedge.friends.utils.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;

/**
 * Listens for player join and quit events.
 *
 * On join:
 *   1. Loads the player's friends into cache (async)
 *   2. Loads the player's settings into cache (async)
 *   3. Notifies online friends that this player joined
 *   4. Checks if today is the player's birthday; if so, sends a birthday wish
 *      to the player and birthday reminders to their online friends (once daily)
 *
 * On quit:
 *   1. Evicts player from friend and settings cache
 */
public class PlayerJoinListener implements Listener {

    private final MiragEdgeFriends plugin;

    /**
     * Tracks which players have already received their birthday notification today.
     * Key: player UUID, Value: notification date (yyyy-MM-dd).
     * Cleared automatically on server restart since the map is in-memory only.
     */
    private final Map<UUID, String> birthdayNotifiedToday = new ConcurrentHashMap<>();

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    public PlayerJoinListener(MiragEdgeFriends plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();

        // Load friends and settings in parallel, then notify online friends
                plugin.getFriendManager().loadPlayer(player.getUniqueId()).thenRun(() ->
                    plugin.getSettingsManager().loadPlayer(player.getUniqueId()).thenRun(() ->
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            notifyFriendsJoined(player);
                            checkBirthday(player);
                            checkUnreadMessages(player);
                            checkFriendAnniversaries(player);
                        })
                    )
                );
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();

        // Unload caches
                plugin.getFriendManager().unloadPlayer(player.getUniqueId());
                plugin.getSettingsManager().unloadPlayer(player.getUniqueId());
                plugin.getFriendGroupManager().unloadPlayer(player.getUniqueId());
                plugin.getBlacklistManager().unloadPlayer(player.getUniqueId());
                plugin.getIntimacyManager().unloadPlayer(player.getUniqueId());

        // Clean up GUI tracking
                plugin.getGuiManager().removePlayer(player.getUniqueId());

                // Clean up navigation stacks
                plugin.getGuiNavigator().clear(player.getUniqueId());
                top.miragedge.friends.bedrock.BedrockFormNav.clear(player.getUniqueId());
            }

    /**
     * Sends join notifications to all online friends who have the feature enabled.
     * Must be called on the main thread (friends are already cached at this point).
     *
     * @param joiningPlayer the player who just joined
     */
    private void notifyFriendsJoined(Player joiningPlayer) {
        plugin.getFriendManager().getFriends(joiningPlayer.getUniqueId()).thenAccept(friends -> {
            for (UUID friendUUID : friends) {
                Player friend = Bukkit.getPlayer(friendUUID);
                if (friend == null) continue;

                // Check if this friend has join notifications enabled
                if (!plugin.getSettingsManager().seesJoinMessages(friendUUID)) continue;

                String msg = plugin.getConfig().getString("messages.friend-join",
                    "&b%player% &a加入了服务器！")
                    .replace("%player%", joiningPlayer.getName());

                ChatUtil.sendPrefixed(friend, msg);
                ChatUtil.playSound(friend, plugin.getConfig().getString("sounds.friend-join",
                    "ENTITY_PLAYER_LEVELUP"));
            }
        });
    }

    /**
     * Checks whether today is the player's birthday. If so and the player has not
     * been notified yet today, sends a birthday wish to the player and birthday
     * reminders to their online friends. Each player is only notified once per day.
     *
     * @param player the player who just joined
     */
    private void checkBirthday(Player player) {
        UUID uuid = player.getUniqueId();

        // Skip if already notified today
        String today = LocalDate.now().format(DATE_FORMATTER);
        if (today.equals(birthdayNotifiedToday.get(uuid))) return;

        // Async DB check for birthday
        plugin.getBirthdayManager().isBirthdayToday(uuid).thenAccept(isBirthday -> {
            if (!isBirthday) return;

            // Mark as notified today (before scheduling, to prevent double-send)
            birthdayNotifiedToday.put(uuid, today);

            // Everything below touches Bukkit API — back to the main thread
            Bukkit.getScheduler().runTask(plugin, () -> {
                // 发送生日祝福给过生日的玩家本人
                String wish = plugin.getConfig().getString("messages.birthday-wish",
                    "&a祝你生日快乐！愿你在新的一岁里平平安安，开开心心！");
                ChatUtil.send(player, wish);

                // 给该玩家的在线好友发送生日提醒
                notifyFriendsOfBirthday(uuid, player.getName());
            });
        });
    }

    /**
         * Sends birthday reminders to the player's online friends who have the
         * join-notification feature enabled.
         *
         * @param birthdayUUID the UUID of the player whose birthday it is
         * @param birthdayName the display name of the birthday player
         */
        private void notifyFriendsOfBirthday(UUID birthdayUUID, String birthdayName) {
            plugin.getFriendManager().getFriends(birthdayUUID).thenAccept(friends -> {
                for (UUID friendUUID : friends) {
                    Player friend = Bukkit.getPlayer(friendUUID);
                    if (friend == null) continue;

                    // Respect each friend's join-notification toggle
                    if (!plugin.getSettingsManager().seesJoinMessages(friendUUID)) continue;

                    String notify = plugin.getConfig().getString("messages.birthday-friend-notify",
                        "&e%player% &a今天过生日！快送上一句祝福吧！")
                        .replace("%player%", birthdayName);

                    ChatUtil.sendPrefixed(friend, notify);
                    ChatUtil.playSound(friend, plugin.getConfig().getString("sounds.friend-join",
                        "ENTITY_PLAYER_LEVELUP"));
                }
            });
        }

        /**
         * 检查玩家是否有未读的离线留言，有则通知。
         */
        private void checkUnreadMessages(Player player) {
            plugin.getOfflineMessageManager().getUnreadCount(player.getUniqueId()).thenAccept(count -> {
                if (count != null && count > 0) {
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        String msg = plugin.getConfig().getString("messages.offline-messages-unread",
                                "&a你有 &e%count% &a条未读离线留言！使用 &f/friend gui &a查看。")
                                .replace("%count%", String.valueOf(count));
                        ChatUtil.sendPrefixed(player, msg);
                        ChatUtil.playSound(player, plugin.getConfig().getString("sounds.friend-join",
                                "ENTITY_PLAYER_LEVELUP"));
                    });
                }
            }).exceptionally(ex -> {
                plugin.getLogger().warning("Failed to check unread messages for " + player.getName() + ": " + ex.getMessage());
                return null;
            });
        }

        /**
         * 检查是否有好友的纪念日（好友配对日期）是今天，有则通知。
         */
        private void checkFriendAnniversaries(Player player) {
            UUID viewerUUID = player.getUniqueId();
            plugin.getFriendManager().getFriends(viewerUUID).thenAccept(friends -> {
                if (friends.isEmpty()) return;

                String today = LocalDate.now().format(DateTimeFormatter.ofPattern("MM-dd"));
                StringBuilder anniversaryNames = new StringBuilder();

                // 逐一检查每个好友的配对日期
                for (UUID friendUUID : friends) {
                    plugin.getDatabase().getFriendSince(viewerUUID, friendUUID).thenAccept(since -> {
                        if (since != null && since > 0) {
                            // Convert epoch seconds to date
                            String friendSinceDate = new java.text.SimpleDateFormat("MM-dd")
                                    .format(new java.util.Date(since));
                            if (today.equals(friendSinceDate)) {
                                String friendName = plugin.getFriendManager().getPlayerName(friendUUID);
                                synchronized (anniversaryNames) {
                                    if (anniversaryNames.length() > 0) {
                                        anniversaryNames.append("、");
                                    }
                                    anniversaryNames.append(friendName);
                                }
                            }
                        }

                        // 检查完所有好友后发送通知
                        // 这里简单处理：在异步中通知
                        String names = anniversaryNames.toString();
                        if (!names.isEmpty()) {
                            Bukkit.getScheduler().runTask(plugin, () -> {
                                String msg = plugin.getConfig().getString("messages.anniversary-today",
                                        "&d今天是 &e%player% &d成为好友的纪念日！")
                                        .replace("%player%", names);
                                ChatUtil.sendPrefixed(player, msg);
                                ChatUtil.playSound(player, plugin.getConfig().getString("sounds.gui-click",
                                        "UI_BUTTON_CLICK"));
                            });
                        }
                    });
                }
            }).exceptionally(ex -> {
                plugin.getLogger().warning("Failed to check anniversaries for " + player.getName() + ": " + ex.getMessage());
                return null;
            });
        }
    }