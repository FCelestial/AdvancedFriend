package top.miragedge.friends.commands;

import top.miragedge.friends.MiragEdgeFriends;
import top.miragedge.friends.commands.PartySubCommand;
import top.miragedge.friends.managers.RequestManager;
import top.miragedge.friends.managers.SettingsManager;
import top.miragedge.friends.utils.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Handles the /friend command and all sub-commands.
 *
 * Sub-commands:
 *   add, remove, accept, deny, list, requests, gui, toggle, party, reload
 */
public class FriendCommand implements CommandExecutor, TabCompleter {

    private final MiragEdgeFriends plugin;

    private final PartySubCommand partySubCommand;
    private final BirthdayCommand birthdayCommand;
    private final FriendGroupCommand friendGroupCommand;
    private final BlacklistCommand blacklistCommand;

    public FriendCommand(MiragEdgeFriends plugin) {
        this.plugin = plugin;
        this.partySubCommand = new PartySubCommand(plugin);
        this.birthdayCommand = new BirthdayCommand(plugin);
        this.friendGroupCommand = new FriendGroupCommand(plugin);
        this.blacklistCommand = new BlacklistCommand(plugin);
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

        if (args.length == 0) {
            sendHelp(player);
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "add"       -> handleAdd(player, args);
            case "remove"    -> handleRemove(player, args);
            case "accept"    -> handleAccept(player, args);
            case "deny"      -> handleDeny(player, args);
            case "list"      -> handleList(player);
            case "requests"  -> handleRequests(player);
            case "gui"       -> handleGUI(player, args);
            case "toggle"    -> handleToggle(player, args);
            case "party"     -> partySubCommand.handle(player, args);
            case "note"      -> handleNote(player, args);
            case "birthday"  -> birthdayCommand.handle(player, args);
            case "group"     -> friendGroupCommand.handle(player, args);
            case "blacklist" -> blacklistCommand.handle(player, args);
            case "reload"    -> handleReload(player);
            default          -> sendHelp(player);
        }

        return true;
    }

    // -----------------------------------------------
    // Sub-command handlers
    // -----------------------------------------------

    private void handleAdd(Player player, String[] args) {
        if (args.length < 2) {
            ChatUtil.sendPrefixed(player, "&c用法: /friend add <玩家>");
            return;
        }

        String targetName = args[1];
        Player target = Bukkit.getPlayer(targetName);

        if (target == null) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.player-not-found",
                    "&c未找到玩家 &e%player%&c。").replace("%player%", targetName));
            return;
        }

        if (target.equals(player)) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.cannot-add-self",
                    "&c你不能把自己添加为好友。"));
            return;
        }

        // Check if already friends (async)
        plugin.getFriendManager().areFriends(player.getUniqueId(), target.getUniqueId()).thenAccept(already -> {
            if (already) {
                Bukkit.getScheduler().runTask(plugin, () ->
                        ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.already-friends",
                                "&c你和 %player% 已经是好友了。").replace("%player%", target.getName()))
                );
                return;
            }

            // Check if target has requests disabled
            if (!plugin.getSettingsManager().acceptsRequests(target.getUniqueId())) {
                // Silently ignore (don't leak toggle status) — or send generic message
                Bukkit.getScheduler().runTask(plugin, () ->
                        ChatUtil.sendPrefixed(player, "&c" + target.getName() + " 当前不接受好友请求。")
                );
                return;
            }

            // Check if a request was already sent
            if (plugin.getRequestManager().hasFriendRequest(player.getUniqueId(), target.getUniqueId())) {
                Bukkit.getScheduler().runTask(plugin, () ->
                        ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.request-already-sent",
                                "&c你已经向 %player% 发送过好友请求了。").replace("%player%", target.getName()))
                );
                return;
            }

            // Check max friends for both sides
            int maxFriends = plugin.getFriendManager().getMaxFriends();
            plugin.getFriendManager().getFriendCount(player.getUniqueId()).thenAccept(myCount -> {
                if (maxFriends > 0 && myCount >= maxFriends) {
                    Bukkit.getScheduler().runTask(plugin, () ->
                            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.friends-full",
                                            "&c你的好友列表已满！（上限 &e%max% 个&c）")
                                    .replace("%max%", String.valueOf(maxFriends)))
                    );
                    return;
                }

                // Send the request
                Bukkit.getScheduler().runTask(plugin, () -> {
                    plugin.getRequestManager().sendFriendRequest(player.getUniqueId(), target.getUniqueId());

                    ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.request-sent",
                            "&a已向 &e%player%&a 发送好友请求！").replace("%player%", target.getName()));

                    ChatUtil.sendFriendRequestNotification(target, player.getName());
                    ChatUtil.playSound(target, plugin.getConfig().getString("sounds.request-received",
                            "ENTITY_EXPERIENCE_ORB_PICKUP"));
                });
            });
        });
    }

    private void handleRemove(Player player, String[] args) {
        if (args.length < 2) {
            ChatUtil.sendPrefixed(player, "&c用法: /friend remove <玩家>");
            return;
        }

        String targetName = args[1];
        OfflinePlayer target = getOfflinePlayer(targetName);

        if (target == null) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.player-not-found",
                    "&c未找到玩家 &e%player%&c。").replace("%player%", targetName));
            return;
        }

        plugin.getFriendManager().areFriends(player.getUniqueId(), target.getUniqueId()).thenAccept(friends -> {
            if (!friends) {
                Bukkit.getScheduler().runTask(plugin, () ->
                        ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.not-friends",
                                "&c你和 %player% 还不是好友。").replace("%player%", targetName))
                );
                return;
            }

            plugin.getFriendManager().removeFriend(player.getUniqueId(), target.getUniqueId())
                    .thenRun(() -> Bukkit.getScheduler().runTask(plugin, () -> {
                        ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.friend-removed",
                                "&c你已将 &e%player% &c从好友列表中移除。").replace("%player%", targetName));

                        // Notify target if online
                        Player onlineTarget = Bukkit.getPlayer(target.getUniqueId());
                        if (onlineTarget != null) {
                            ChatUtil.sendPrefixed(onlineTarget, plugin.getConfig().getString(
                                    "messages.friend-removed-notify",
                                    "&e%player% &c将你从其好友列表中移除了。"
                            ).replace("%player%", player.getName()));
                        }

                        ChatUtil.playSound(player, plugin.getConfig().getString("sounds.friend-removed",
                                "BLOCK_NOTE_BLOCK_BASS"));
                    }));
        });
    }

    private void handleAccept(Player player, String[] args) {
        if (args.length < 2) {
            ChatUtil.sendPrefixed(player, "&c用法: /friend accept <玩家>");
            return;
        }

        String senderName = args[1];
        Player sender = Bukkit.getPlayer(senderName);

        if (sender == null) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.player-not-found",
                    "&c未找到玩家 &e%player%&c。").replace("%player%", senderName));
            return;
        }

        if (!plugin.getRequestManager().hasFriendRequest(sender.getUniqueId(), player.getUniqueId())) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.no-pending-request",
                    "&c%player% 没有向你发送待处理的好友请求。").replace("%player%", senderName));
            return;
        }

        // Cancel the expiry task
        plugin.getRequestManager().cancelFriendRequest(sender.getUniqueId(), player.getUniqueId());

        // Add friendship
        plugin.getFriendManager().addFriend(player.getUniqueId(), sender.getUniqueId())
                .thenRun(() -> Bukkit.getScheduler().runTask(plugin, () -> {
                    ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.request-accepted",
                            "&a你和 &e%player%&a 已成为好友！").replace("%player%", sender.getName()));

                    ChatUtil.sendPrefixed(sender, plugin.getConfig().getString("messages.request-accepted-notify",
                            "&e%player% &a接受了你的好友请求！").replace("%player%", player.getName()));

                    ChatUtil.playSound(player, plugin.getConfig().getString("sounds.request-accepted",
                            "UI_TOAST_CHALLENGE_COMPLETE"));
                    ChatUtil.playSound(sender, plugin.getConfig().getString("sounds.request-accepted",
                            "UI_TOAST_CHALLENGE_COMPLETE"));
                }));
    }

    private void handleDeny(Player player, String[] args) {
        if (args.length < 2) {
            ChatUtil.sendPrefixed(player, "&c用法: /friend deny <玩家>");
            return;
        }

        String senderName = args[1];
        Player sender = Bukkit.getPlayer(senderName);

        UUID senderUUID;
        if (sender != null) {
            senderUUID = sender.getUniqueId();
        } else {
            OfflinePlayer offline = getOfflinePlayer(senderName);
            if (offline == null) {
                ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.player-not-found",
                        "&c未找到玩家 &e%player%&c。").replace("%player%", senderName));
                return;
            }
            senderUUID = offline.getUniqueId();
        }

        if (!plugin.getRequestManager().hasFriendRequest(senderUUID, player.getUniqueId())) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.no-pending-request",
                    "&c%player% 没有向你发送待处理的好友请求。").replace("%player%", senderName));
            return;
        }

        plugin.getRequestManager().cancelFriendRequest(senderUUID, player.getUniqueId());

        ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.request-denied",
                "&c你拒绝了 &e%player%&c 的好友请求。").replace("%player%", senderName));

        if (sender != null) {
            ChatUtil.sendPrefixed(sender, plugin.getConfig().getString("messages.request-denied-notify",
                    "&e%player% &c拒绝了你的好友请求。").replace("%player%", player.getName()));
            ChatUtil.playSound(sender, plugin.getConfig().getString("sounds.request-denied",
                    "ENTITY_VILLAGER_NO"));
        }
    }

    private void handleList(Player player) {
        plugin.getFriendManager().getFriends(player.getUniqueId()).thenAccept(friends -> {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (friends.isEmpty()) {
                    ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.no-friends",
                            "&c你还没有好友。使用 &e/friend add <玩家名> &c来添加好友吧！"));
                    return;
                }

                long onlineCount = friends.stream()
                        .filter(uuid -> Bukkit.getPlayer(uuid) != null)
                        .count();

                String header = plugin.getConfig().getString("messages.friend-list-header",
                                "&8&m---&r &b好友 &7(%online%/%total% 在线) &8&m---")
                        .replace("%online%", String.valueOf(onlineCount))
                        .replace("%total%", String.valueOf(friends.size()));

                ChatUtil.send(player, header);

                for (UUID uuid : friends) {
                    boolean online = Bukkit.getPlayer(uuid) != null;
                    String name = plugin.getFriendManager().getPlayerName(uuid);
                    String entryKey = online ? "messages.friend-list-entry-online" : "messages.friend-list-entry-offline";
                    String entry = plugin.getConfig().getString(entryKey, online
                            ? " &a● &e%player% &7(在线)"
                            : " &7● &e%player% &7(离线)"
                    ).replace("%player%", name);
                    ChatUtil.send(player, entry);
                }
            });
        });
    }

    private void handleRequests(Player player) {
        Set<UUID> pending = plugin.getRequestManager().getPendingRequestsFor(player.getUniqueId());

        if (pending.isEmpty()) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.no-requests",
                    "&c你没有任何待处理的好友请求。"));
            return;
        }

        ChatUtil.send(player, plugin.getConfig().getString("messages.requests-header",
                "&8&m---&r &b待处理请求 &8&m---"));

        int expireSecs = plugin.getRequestManager().getExpireSeconds();
        for (UUID uuid : pending) {
            String name = plugin.getFriendManager().getPlayerName(uuid);
            String entry = plugin.getConfig().getString("messages.requests-entry",
                            " &e%player% &7(剩余 &f%seconds%秒&7)")
                    .replace("%player%", name)
                    .replace("%seconds%", String.valueOf(expireSecs));
            ChatUtil.send(player, entry);
        }
    }

    private void handleGUI(Player player, String[] args) {
        MiragEdgeFriends.openMain(player);
    }

    private void handleToggle(Player player, String[] args) {
        if (args.length < 2) {
            ChatUtil.sendPrefixed(player, "&c用法: /friend toggle <requests|joinmessages|party>");
            return;
        }

        SettingsManager sm = plugin.getSettingsManager();
        String key = args[1].toLowerCase();

        String onKey, offKey;
        switch (key) {
            case "requests" -> {
                onKey = "messages.toggle-requests-on";
                offKey = "messages.toggle-requests-off";
            }
            case "joinmessages" -> {
                key = SettingsManager.KEY_JOIN_MESSAGES;
                onKey = "messages.toggle-join-on";
                offKey = "messages.toggle-join-off";
            }
            case "party" -> {
                onKey = "messages.toggle-party-on";
                offKey = "messages.toggle-party-off";
            }
            default -> {
                ChatUtil.sendPrefixed(player, "&c未知的设置项。可选: requests, joinmessages, party");
                return;
            }
        }

        boolean newVal = sm.toggleSetting(player.getUniqueId(), key);
        String msgKey = newVal ? onKey : offKey;
        ChatUtil.sendPrefixed(player, plugin.getConfig().getString(msgKey, newVal ? "&a已开启。" : "&c已关闭。"));
    }

    private void handleNote(Player player, String[] args) {
        if (!player.hasPermission("miragedgefriends.note")) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.no-permission",
                    "&c你没有权限使用此命令。"));
            return;
        }

        if (args.length < 2) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.note-usage",
                    "&c用法: /friend note <好友> <备注> 或 /friend note <好友> remove"));
            return;
        }

        String friendName = args[1];
        Player friend = Bukkit.getPlayer(friendName);
        if (friend == null) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.player-offline",
                    "&c玩家 &e%player% &c不在线。").replace("%player%", friendName));
            return;
        }

        UUID friendUUID = friend.getUniqueId();

        // 先检查是否是好友
        plugin.getFriendManager().areFriends(player.getUniqueId(), friendUUID).thenAccept(friends -> {
            if (!friends) {
                Bukkit.getScheduler().runTask(plugin, () ->
                        ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.not-friends",
                                "&c你和 &e%player% &c不是好友关系。").replace("%player%", friendName)));
                return;
            }

            if (args.length < 3) {
                // 查看当前备注
                plugin.getFriendGroupManager().getNote(player.getUniqueId(), friendUUID)
                        .thenAccept(note -> Bukkit.getScheduler().runTask(plugin, () -> {
                            if (note == null || note.isEmpty()) {
                                ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.note-empty",
                                        "&c你还没有给 &e%player% &c设置备注。").replace("%player%", friendName));
                            } else {
                                ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.note-view",
                                        "&e%player% &a的备注: &f%note%")
                                        .replace("%player%", friendName)
                                        .replace("%note%", note));
                            }
                        }));
                return;
            }

            String noteText = String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length));

            if (noteText.equalsIgnoreCase("remove")) {
                // 删除备注
                plugin.getFriendGroupManager().removeNote(player.getUniqueId(), friendUUID)
                        .thenRun(() -> Bukkit.getScheduler().runTask(plugin, () ->
                                ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.note-removed",
                                        "&c已删除 &e%player% &c的备注。").replace("%player%", friendName))));
                return;
            }

            // 设置备注
            if (noteText.length() > 64) {
                ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.note-too-long",
                        "&c备注不能超过 64 个字符。"));
                return;
            }

            plugin.getFriendGroupManager().setNote(player.getUniqueId(), friendUUID, noteText)
                    .thenRun(() -> Bukkit.getScheduler().runTask(plugin, () ->
                            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.note-set",
                                    "&a已设置 &e%player% &a的备注: &f%note%")
                                    .replace("%player%", friendName)
                                    .replace("%note%", noteText))));
        });
    }

    private void handleReload(Player player) {
        if (!player.hasPermission("miragedgefriends.reload")) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.no-permission",
                    "&c你没有权限执行此操作。"));
            return;
        }
        plugin.reload();
        ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.plugin-reloaded",
                "&a锐界社交已重新加载。"));
    }

    // -----------------------------------------------
    // Helpers
    // -----------------------------------------------

    private OfflinePlayer getOfflinePlayer(String name) {
        // Check online first
        Player online = Bukkit.getPlayer(name);
        if (online != null) return online;

        // Search offline (may be slow on large servers but acceptable for a command)
        @SuppressWarnings("deprecation")
        OfflinePlayer offline = Bukkit.getOfflinePlayer(name);
        return offline.hasPlayedBefore() ? offline : null;
    }

    private void sendHelp(Player player) {
            ChatUtil.send(player, "<gradient:#FF8C00:#FFD700>&m                                        </gradient>");
            ChatUtil.send(player, "  <gradient:#FF8C00:#FFD700>MiragEdgeFriends</gradient> &8— &7好友系统");
            ChatUtil.send(player, "<gradient:#FF8C00:#FFD700>&m                                        </gradient>");
            ChatUtil.send(player, "  &8<> &7= 必填 &8| &8[] &7= 可选");
            ChatUtil.send(player, "");
            // 好友
            ChatUtil.send(player, "  &#FF8C00/friend add &8<&7玩家&8>         &f» &7发送好友请求");
            ChatUtil.send(player, "  &#FF8C00/friend remove &8<&7玩家&8>      &f» &7删除好友");
            ChatUtil.send(player, "  &#FF8C00/friend accept &8<&7玩家&8>      &f» &7接受好友请求");
            ChatUtil.send(player, "  &#FF8C00/friend deny &8<&7玩家&8>        &f» &7拒绝好友请求");
            ChatUtil.send(player, "  &#FF8C00/friend list                   &f» &7查看好友列表");
            ChatUtil.send(player, "  &#FF8C00/friend requests               &f» &7查看待处理请求");
            ChatUtil.send(player, "  &#FF8C00/friend gui                    &f» &7打开好友界面");
            ChatUtil.send(player, "  &#FF8C00/fmsg &8<&7玩家&8> &8<&7消息&8>       &f» &7发送好友私信");
            ChatUtil.send(player, "  &#FF8C00/friend note &8<&7好友&8> &8[&7备注&8] &f» &7设置/查看好友备注");
            ChatUtil.send(player, "  &#FF8C00/friend toggle &8<&7设置&8>     &f» &7切换设置");
            ChatUtil.send(player, "  &#FF8C00/friend birthday &8[&7子命令&8]   &f» &7生日系统");
            ChatUtil.send(player, "  &#FF8C00/friend group &8<&7子命令&8>     &f» &7好友分组");
            ChatUtil.send(player, "  &#FF8C00/friend blacklist &8<&7子命令&8>  &f» &7黑名单管理");
            ChatUtil.send(player, "");
            // 队伍
            ChatUtil.send(player, "  &#FFD700/friend party                 &f» &7队伍系统帮助");
            ChatUtil.send(player, "  &#FFD700/friend party create          &f» &7创建队伍");
            ChatUtil.send(player, "  &#FFD700/friend party invite &8<&7玩家&8>   &f» &7邀请玩家");
            ChatUtil.send(player, "  &#FFD700/friend party chat &8<&7消息&8>     &f» &7队伍聊天");
            ChatUtil.send(player, "  &#FFD700/friend party chat always     &f» &7开启常驻队伍聊天");
            ChatUtil.send(player, "  &#FFD700/friend party chat disable    &f» &7关闭常驻队伍聊天");
            ChatUtil.send(player, "<gradient:#FF8C00:#FFD700>&m                                        </gradient>");
        }

    // -----------------------------------------------
    // Tab completion
    // -----------------------------------------------

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!(sender instanceof Player)) return Collections.emptyList();

    if (args.length == 1) {
        List<String> subs = Arrays.asList(
                "add", "remove", "accept", "deny", "list", "requests",
                "gui", "toggle", "party", "note", "birthday",
                "group", "blacklist", "reload"
        );
        return filterStart(subs, args[0]);
    }

    if (args.length == 2) {
        switch (args[0].toLowerCase()) {
            case "add", "remove", "accept", "deny", "note" -> {
                return Bukkit.getOnlinePlayers().stream()
                        .map(Player::getName)
                        .filter(n -> n.toLowerCase().startsWith(args[1].toLowerCase()))
                        .collect(Collectors.toList());
            }
            case "toggle" -> {
                return filterStart(Arrays.asList("requests", "joinmessages", "party"), args[1]);
            }
            case "party" -> {
                return filterStart(Arrays.asList(
                        "create", "invite", "accept", "decline", "kick",
                        "leave", "disband", "list", "chat"), args[1]);
            }
            case "birthday" -> {
                return filterStart(Arrays.asList("set", "remove", "view"), args[1]);
            }
            case "group" -> {
                return filterStart(Arrays.asList("create", "delete", "set", "list"), args[1]);
            }
            case "blacklist" -> {
                return filterStart(Arrays.asList("add", "remove", "list"), args[1]);
            }
        }
    }

    if (args.length == 3) {
        switch (args[0].toLowerCase()) {
            case "party" -> {
                switch (args[1].toLowerCase()) {
                    case "invite", "kick" -> {
                        return Bukkit.getOnlinePlayers().stream()
                                .map(Player::getName)
                                .filter(n -> n.toLowerCase().startsWith(args[2].toLowerCase()))
                                .collect(Collectors.toList());
                    }
                    case "chat" -> {
                        return filterStart(Arrays.asList("always", "disable"), args[2]);
                    }
                }
            }
            case "birthday" -> {
                if (args[1].equalsIgnoreCase("set")) {
                    return filterStart(Arrays.asList("MM-DD"), args[2]);
                }
                if (args[1].equalsIgnoreCase("view")) {
                    return Bukkit.getOnlinePlayers().stream()
                            .map(Player::getName)
                            .filter(n -> n.toLowerCase().startsWith(args[2].toLowerCase()))
                            .collect(Collectors.toList());
                }
            }
            case "group" -> {
                if (args[1].equalsIgnoreCase("set")) {
                    return Bukkit.getOnlinePlayers().stream()
                            .map(Player::getName)
                            .filter(n -> n.toLowerCase().startsWith(args[2].toLowerCase()))
                            .collect(Collectors.toList());
                }
            }
            case "blacklist" -> {
                if (args[1].equalsIgnoreCase("add") || args[1].equalsIgnoreCase("remove")) {
                    return Bukkit.getOnlinePlayers().stream()
                            .map(Player::getName)
                            .filter(n -> n.toLowerCase().startsWith(args[2].toLowerCase()))
                            .collect(Collectors.toList());
                }
            }
        }
    }

    return Collections.emptyList();
    }

private List<String> filterStart(List<String> list, String prefix) {
        return list.stream()
                .filter(s -> s.toLowerCase().startsWith(prefix.toLowerCase()))
                .collect(Collectors.toList());
    }
}