package top.miragedge.friends.commands;

import top.miragedge.friends.MiragEdgeFriends;
import top.miragedge.friends.managers.IntimacyManager;
import top.miragedge.friends.utils.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Handles /fmsg — private messaging between friends.
 * Tracks the last message recipient per player for future reply support.
 */
public class FriendMessageCommand implements CommandExecutor, TabCompleter {

    private final MiragEdgeFriends plugin;

    /** Tracks the last player each sender messaged. Used for /r (reply) support if added later. */
    private final Map<UUID, UUID> lastRecipient = new ConcurrentHashMap<>();

    public FriendMessageCommand(MiragEdgeFriends plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ChatUtil.colorize("&c该命令只能由玩家使用。"));
            return true;
        }

        if (!player.hasPermission("miragedgefriends.use")) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.no-permission",
                "&c你没有权限执行此操作。"));
            return true;
        }

        if (args.length < 2) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.msg-usage", "&c用法: /fmsg <玩家> <消息>"));
            return true;
        }

        String targetName = args[0];
        String message = String.join(" ", Arrays.copyOfRange(args, 1, args.length));

        // Check online first
        Player target = Bukkit.getPlayer(targetName);

        // Self-check
        if (target != null && target.equals(player)) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.msg-cannot-self", "&c你不能给自己发送消息。"));
            return true;
        }

        // Resolve target UUID
        final UUID targetUUID;
        final boolean isOnline;
        if (target != null) {
            targetUUID = target.getUniqueId();
            isOnline = true;
        } else {
            // Offline player — resolve via offline player cache
            @SuppressWarnings("deprecation")
            OfflinePlayer offline = Bukkit.getOfflinePlayer(targetName);
            if (!offline.hasPlayedBefore()) {
                ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.player-not-found",
                    "&c未找到玩家 &e%player%&c。").replace("%player%", targetName));
                return true;
            }
            targetUUID = offline.getUniqueId();
            isOnline = false;
        }

        // Friendship check + intimacy check + send/save
        plugin.getFriendManager().areFriends(player.getUniqueId(), targetUUID).thenAccept(friends -> {
            if (!friends) {
                Bukkit.getScheduler().runTask(plugin, () ->
                    ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.player-not-friend",
                        "&c%player% 不在你的好友列表中。").replace("%player%", targetName)));
                return;
            }

            if (isOnline) {
                // Online: send directly on main thread
                Bukkit.getScheduler().runTask(plugin, () -> {
                    Player p = Bukkit.getPlayer(targetUUID);
                    if (p == null || !p.isOnline()) {
                        ChatUtil.sendPrefixed(player, "&c目标已离线，消息未能送达。");
                        return;
                    }

                    String sentFormat = plugin.getConfig().getString("messages.msg-format-sent",
                        "&7[&b好友 &7→ &e%player%&7] &f%message%")
                        .replace("%player%", targetName)
                        .replace("%message%", message);

                    String receivedFormat = plugin.getConfig().getString("messages.msg-format-received",
                        "&7[&e%player% &7→ &b好友&7] &f%message%")
                        .replace("%player%", player.getName())
                        .replace("%message%", message);

                    ChatUtil.send(player, sentFormat);
                    ChatUtil.send(p, receivedFormat);

                    lastRecipient.put(player.getUniqueId(), targetUUID);
                    lastRecipient.put(targetUUID, player.getUniqueId());

                    ChatUtil.playSound(player, plugin.getConfig().getString("sounds.message-sent",
                        "ENTITY_EXPERIENCE_ORB_PICKUP"));
                    ChatUtil.playSound(p, plugin.getConfig().getString("sounds.message-received",
                        "ENTITY_EXPERIENCE_ORB_PICKUP"));
                });
            } else {
                // Offline: check intimacy level >= 3 and save offline message
                plugin.getIntimacyManager().getIntimacy(player.getUniqueId(), targetUUID).thenAccept(intimacy -> {
                    int level = plugin.getIntimacyManager().getIntimacyLevel(intimacy);
                    if (level < IntimacyManager.LEVEL_OFFLINE_MSG) {
                        Bukkit.getScheduler().runTask(plugin, () ->
                            ChatUtil.sendPrefixed(player, "&c亲密度不足，需要亲密等级 &e" + IntimacyManager.LEVEL_OFFLINE_MSG + " &c才能发送离线留言。"));
                        return;
                    }

                    // Check message count limit (max 20 per recipient)
                    plugin.getOfflineMessageManager().getUnreadCount(targetUUID).thenAccept(count -> {
                        if (count != null && count >= 20) {
                            Bukkit.getScheduler().runTask(plugin, () ->
                                ChatUtil.sendPrefixed(player, "&c该玩家的离线留言已满（上限20条），请稍后再试。"));
                            return;
                        }

                        // Save the offline message
                        plugin.getOfflineMessageManager().saveMessage(player.getUniqueId(), targetUUID, message)
                            .thenRun(() -> Bukkit.getScheduler().runTask(plugin, () -> {
                                ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.offline-messages-sent",
                                    "&a留言已发送，&e%player% &a上线后将收到你的消息。")
                                    .replace("%player%", targetName));
                                lastRecipient.put(player.getUniqueId(), targetUUID);
                            }))
                            .exceptionally(ex -> {
                                plugin.getLogger().warning("Failed to save offline message from " + player.getName() + " to " + targetName + ": " + ex.getMessage());
                                Bukkit.getScheduler().runTask(plugin, () ->
                                    ChatUtil.sendPrefixed(player, "&c留言保存失败，请稍后重试。"));
                                return null;
                            });
                    });
                });
            }
        });

        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!(sender instanceof Player player)) return Collections.emptyList();

        if (args.length == 1) {
            // Only suggest online friends
            Set<UUID>[] cachedFriends = new Set[]{null};
            plugin.getFriendManager().getFriends(player.getUniqueId()).thenAccept(f -> cachedFriends[0] = f);

            return Bukkit.getOnlinePlayers().stream()
                .filter(p -> !p.equals(player))
                .map(Player::getName)
                .filter(n -> n.toLowerCase().startsWith(args[0].toLowerCase()))
                .collect(Collectors.toList());
        }

        return Collections.emptyList();
    }

    /**
     * Returns the last UUID this player sent a message to.
     */
    public Optional<UUID> getLastRecipient(UUID senderUUID) {
        return Optional.ofNullable(lastRecipient.get(senderUUID));
    }
}