package top.miragedge.friends.commands;

import top.miragedge.friends.MiragEdgeFriends;
import top.miragedge.friends.utils.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 处理 /friend blacklist 子命令。
 * 子命令: add <player>, remove <player>, list
 */
public class BlacklistCommand {

    private final MiragEdgeFriends plugin;

    public BlacklistCommand(MiragEdgeFriends plugin) {
        this.plugin = plugin;
    }

    public void handle(Player player, String[] args) {
        if (!player.hasPermission("miragedgefriends.blacklist")) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.no-permission",
                    "&c你没有权限使用此命令。"));
            return;
        }

        if (args.length < 2) {
            sendBlacklistHelp(player);
            return;
        }

        switch (args[1].toLowerCase()) {
            case "add"    -> handleAdd(player, args);
            case "remove" -> handleRemove(player, args);
            case "list"   -> handleList(player);
            default       -> sendBlacklistHelp(player);
        }
    }

    /**
     * /friend blacklist add <player> — 拉黑玩家
     */
    private void handleAdd(Player player, String[] args) {
        if (args.length < 3) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.blacklist-add-usage",
                    "&c用法: /friend blacklist add <玩家>"));
            return;
        }

        String targetName = args[2];
        Player target = Bukkit.getPlayer(targetName);

        if (target == null) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.player-offline",
                    "&c玩家 &e%player% &c不在线。").replace("%player%", targetName));
            return;
        }

        if (target.equals(player)) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.blacklist-cannot-self",
                    "&c你不能拉黑自己。"));
            return;
        }

        UUID targetUUID = target.getUniqueId();

        // 检查是否已在黑名单
        plugin.getBlacklistManager().isBlocked(player.getUniqueId(), targetUUID).thenAccept(blocked -> {
            if (blocked) {
                Bukkit.getScheduler().runTask(plugin, () ->
                        ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.blacklist-already-blocked",
                                "&c&e%player% &c已在你的黑名单中。").replace("%player%", target.getName())));
                return;
            }

            plugin.getBlacklistManager().blockPlayer(player.getUniqueId(), targetUUID)
                    .thenRun(() -> Bukkit.getScheduler().runTask(plugin, () -> {
                        ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.blacklist-added",
                                "&c已将 &e%player% &c加入黑名单。").replace("%player%", target.getName()));

                        // 如果已是好友，自动解除好友关系
                        plugin.getFriendManager().areFriends(player.getUniqueId(), targetUUID)
                                .thenAccept(friends -> {
                                    if (friends) {
                                        plugin.getFriendManager().removeFriend(player.getUniqueId(), targetUUID);
                                    }
                                });
                    }));
        });
    }

    /**
     * /friend blacklist remove <player> — 移出黑名单
     */
    private void handleRemove(Player player, String[] args) {
        if (args.length < 3) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.blacklist-remove-usage",
                    "&c用法: /friend blacklist remove <玩家>"));
            return;
        }

        String targetName = args[2];

        // 尝试获取在线玩家
        Player target = Bukkit.getPlayer(targetName);
        UUID targetUUID;

        if (target != null) {
            targetUUID = target.getUniqueId();
        } else {
            @SuppressWarnings("deprecation")
            OfflinePlayer offline = Bukkit.getOfflinePlayer(targetName);
            if (offline.hasPlayedBefore()) {
                targetUUID = offline.getUniqueId();
            } else {
                ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.player-not-found",
                        "&c玩家 &e%player% &c未找到。").replace("%player%", targetName));
                return;
            }
        }

        plugin.getBlacklistManager().isBlocked(player.getUniqueId(), targetUUID).thenAccept(blocked -> {
            if (!blocked) {
                Bukkit.getScheduler().runTask(plugin, () ->
                        ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.blacklist-not-blocked",
                                "&c&e%player% &c不在你的黑名单中。").replace("%player%", targetName)));
                return;
            }

            plugin.getBlacklistManager().unblockPlayer(player.getUniqueId(), targetUUID)
                    .thenRun(() -> Bukkit.getScheduler().runTask(plugin, () ->
                            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.blacklist-removed",
                                    "&a已将 &e%player% &a移出黑名单。").replace("%player%", targetName))));
        });
    }

    /**
     * /friend blacklist list — 查看黑名单列表
     */
    private void handleList(Player player) {
        plugin.getBlacklistManager().getBlacklist(player.getUniqueId()).thenAccept(blockedList -> {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (blockedList.isEmpty()) {
                    ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.blacklist-empty",
                            "&a你的黑名单是空的。"));
                    return;
                }

                ChatUtil.send(player, plugin.getConfig().getString("messages.blacklist-list-header",
                        "&8&m---&r &b黑名单 &7(%count% 人) &8&m---")
                        .replace("%count%", String.valueOf(blockedList.size())));

                for (UUID uuid : blockedList) {
                    String name = plugin.getFriendManager().getPlayerName(uuid);
                    ChatUtil.send(player, "  &c● &e" + name);
                }
            });
        });
    }

    private void sendBlacklistHelp(Player player) {
        ChatUtil.send(player, "  &#FF8C00/friend blacklist add &8<&7玩家&8>    &f» &7拉黑玩家");
        ChatUtil.send(player, "  &#FF8C00/friend blacklist remove &8<&7玩家&8> &f» &7移出黑名单");
        ChatUtil.send(player, "  &#FF8C00/friend blacklist list           &f» &7查看黑名单列表");
    }

    public List<String> getTabCompletions(String[] args) {
        if (args.length == 2) {
            return Arrays.asList("add", "remove", "list");
        }
        if (args.length == 3) {
            String sub = args[1].toLowerCase();
            if (sub.equals("add") || sub.equals("remove")) {
                return Bukkit.getOnlinePlayers().stream()
                        .map(Player::getName)
                        .filter(n -> n.toLowerCase().startsWith(args[2].toLowerCase()))
                        .collect(Collectors.toList());
            }
        }
        return java.util.Collections.emptyList();
    }
}