package top.miragedge.friends.commands;

import top.miragedge.friends.MiragEdgeFriends;
import top.miragedge.friends.utils.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 处理 /friend group 子命令。
 * 子命令: create <name>, delete <name>, set <friend> <group>, list
 */
public class FriendGroupCommand {

    private final MiragEdgeFriends plugin;

    public FriendGroupCommand(MiragEdgeFriends plugin) {
        this.plugin = plugin;
    }

    public void handle(Player player, String[] args) {
        if (!player.hasPermission("miragedgefriends.group")) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.no-permission",
                    "&c你没有权限使用此命令。"));
            return;
        }

        if (args.length < 2) {
            sendGroupHelp(player);
            return;
        }

        switch (args[1].toLowerCase()) {
            case "create" -> handleCreate(player, args);
            case "delete" -> handleDelete(player, args);
            case "set"    -> handleSet(player, args);
            case "list"   -> handleList(player);
            default       -> sendGroupHelp(player);
        }
    }

    /**
     * /friend group create <name> — 创建分组
     */
    private void handleCreate(Player player, String[] args) {
        if (args.length < 3) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.group-create-usage",
                    "&c用法: /friend group create <名称>"));
            return;
        }

        String groupName = args[2];

        // 检查分组名称长度
        if (groupName.length() > 32) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.group-name-too-long",
                    "&c分组名称不能超过 32 个字符。"));
            return;
        }

        // 检查是否已存在同名分组
        plugin.getFriendGroupManager().getGroups(player.getUniqueId()).thenAccept(groups -> {
            if (groups.contains(groupName)) {
                Bukkit.getScheduler().runTask(plugin, () ->
                        ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.group-already-exists",
                                "&c分组 &e%name% &c已存在。").replace("%name%", groupName)));
                return;
            }

            plugin.getFriendGroupManager().createGroup(player.getUniqueId(), groupName)
                    .thenRun(() -> Bukkit.getScheduler().runTask(plugin, () ->
                            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.group-created",
                                    "&a分组 &e%name% &a已创建！").replace("%name%", groupName))));
        });
    }

    /**
     * /friend group delete <name> — 删除分组
     */
    private void handleDelete(Player player, String[] args) {
        if (args.length < 3) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.group-delete-usage",
                    "&c用法: /friend group delete <名称>"));
            return;
        }

        String groupName = args[2];

        plugin.getFriendGroupManager().getGroups(player.getUniqueId()).thenAccept(groups -> {
            if (!groups.contains(groupName)) {
                Bukkit.getScheduler().runTask(plugin, () ->
                        ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.group-not-found",
                                "&c分组 &e%name% &c不存在。").replace("%name%", groupName)));
                return;
            }

            plugin.getFriendGroupManager().deleteGroup(player.getUniqueId(), groupName)
                    .thenRun(() -> Bukkit.getScheduler().runTask(plugin, () ->
                            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.group-deleted",
                                    "&c分组 &e%name% &c已删除，其中的好友已恢复为默认分组。")
                                    .replace("%name%", groupName))));
        });
    }

    /**
     * /friend group set <friend> <group> — 设置好友的分组
     */
    private void handleSet(Player player, String[] args) {
        if (args.length < 4) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.group-set-usage",
                    "&c用法: /friend group set <好友> <分组名称>"));
            return;
        }

        String friendName = args[2];
        String groupName = args[3];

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

            // 检查分组是否存在
            plugin.getFriendGroupManager().getGroups(player.getUniqueId()).thenAccept(groups -> {
                if (!groups.contains(groupName)) {
                    Bukkit.getScheduler().runTask(plugin, () ->
                            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.group-not-found",
                                    "&c分组 &e%name% &c不存在。请先使用 &e/friend group create <name> &c创建。")
                                    .replace("%name%", groupName)));
                    return;
                }

                plugin.getFriendGroupManager().setFriendGroup(player.getUniqueId(), friendUUID, groupName)
                        .thenRun(() -> Bukkit.getScheduler().runTask(plugin, () ->
                                ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.group-set",
                                        "&a已将 &e%player% &a分配到分组 &e%name%&a！")
                                        .replace("%player%", friendName)
                                        .replace("%name%", groupName))));
            });
        });
    }

    /**
     * /friend group list — 列出所有分组及成员数量
     */
    private void handleList(Player player) {
        plugin.getFriendGroupManager().getGroups(player.getUniqueId()).thenAccept(groups -> {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (groups.isEmpty()) {
                    ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.group-list-empty",
                            "&c你还没有创建任何分组。使用 &e/friend group create <name> &c来创建。"));
                    return;
                }

                ChatUtil.send(player, plugin.getConfig().getString("messages.group-list-header",
                        "&8&m---&r &b我的分组 &8&m---"));

                for (String group : groups) {
                    plugin.getFriendGroupManager().getGroupMembers(player.getUniqueId(), group)
                            .thenAccept(members -> Bukkit.getScheduler().runTask(plugin, () -> {
                                int count = members.size();
                                ChatUtil.send(player, "  &e" + group + " &7(&f" + count + " &7人)");
                            }));
                }
            });
        });
    }

    private void sendGroupHelp(Player player) {
        ChatUtil.send(player, "  &#FF8C00/friend group create &8<&7名称&8>    &f» &7创建好友分组");
        ChatUtil.send(player, "  &#FF8C00/friend group delete &8<&7名称&8>    &f» &7删除好友分组");
        ChatUtil.send(player, "  &#FF8C00/friend group set &8<&7好友&8> <&7分组&8> &f» &7设置好友分组");
        ChatUtil.send(player, "  &#FF8C00/friend group list              &f» &7列出所有分组");
    }

    public List<String> getTabCompletions(String[] args) {
        if (args.length == 2) {
            return Arrays.asList("create", "delete", "set", "list");
        }
        if (args.length == 3) {
            String sub = args[1].toLowerCase();
            if (sub.equals("set")) {
                return Bukkit.getOnlinePlayers().stream()
                        .map(Player::getName)
                        .filter(n -> n.toLowerCase().startsWith(args[2].toLowerCase()))
                        .collect(Collectors.toList());
            }
            // create/delete: 不需要补全或从已有分组补全
            if (sub.equals("delete")) {
                // 无法异步获取，返回空
                return java.util.Collections.emptyList();
            }
        }
        if (args.length == 4) {
            if (args[1].equalsIgnoreCase("set")) {
                // 返回空，因为无法在此处异步获取分组列表
                return java.util.Collections.emptyList();
            }
        }
        return java.util.Collections.emptyList();
    }
}