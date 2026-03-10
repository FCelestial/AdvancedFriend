package me.execute.advancedfriends.commands;

import me.execute.advancedfriends.AdvancedFriends;
import me.execute.advancedfriends.commands.PartySubCommand;
import me.execute.advancedfriends.managers.RequestManager;
import me.execute.advancedfriends.managers.SettingsManager;
import me.execute.advancedfriends.utils.ChatUtil;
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
 *   add, remove, accept, deny, list, requests, gui, tp, tpaccept, tpdeny, toggle, party, reload
 */
public class FriendCommand implements CommandExecutor, TabCompleter {

    private final AdvancedFriends plugin;

    private final PartySubCommand partySubCommand;

    public FriendCommand(AdvancedFriends plugin) {
        this.plugin = plugin;
        this.partySubCommand = new PartySubCommand(plugin);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ChatUtil.colorize("&cThis command can only be used by players."));
            return true;
        }

        if (!player.hasPermission("advancedfriends.use")) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.no-permission",
                    "&cYou do not have permission to do that."));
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
            case "tp"        -> handleTP(player, args);
            case "tpaccept"  -> handleTPAccept(player, args);
            case "tpdeny"    -> handleTPDeny(player, args);
            case "toggle"    -> handleToggle(player, args);
            case "party"     -> partySubCommand.handle(player, args);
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
            ChatUtil.sendPrefixed(player, "&cUsage: /friend add <player>");
            return;
        }

        String targetName = args[1];
        Player target = Bukkit.getPlayer(targetName);

        if (target == null) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.player-not-found",
                    "&cPlayer &e%player% &cwas not found.").replace("%player%", targetName));
            return;
        }

        if (target.equals(player)) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.cannot-add-self",
                    "&cYou cannot add yourself as a friend."));
            return;
        }

        // Check if already friends (async)
        plugin.getFriendManager().areFriends(player.getUniqueId(), target.getUniqueId()).thenAccept(already -> {
            if (already) {
                Bukkit.getScheduler().runTask(plugin, () ->
                        ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.already-friends",
                                "&cYou are already friends with %player%.").replace("%player%", target.getName()))
                );
                return;
            }

            // Check if target has requests disabled
            if (!plugin.getSettingsManager().acceptsRequests(target.getUniqueId())) {
                // Silently ignore (don't leak toggle status) — or send generic message
                Bukkit.getScheduler().runTask(plugin, () ->
                        ChatUtil.sendPrefixed(player, "&c" + target.getName() + " is not accepting friend requests.")
                );
                return;
            }

            // Check if a request was already sent
            if (plugin.getRequestManager().hasFriendRequest(player.getUniqueId(), target.getUniqueId())) {
                Bukkit.getScheduler().runTask(plugin, () ->
                        ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.request-already-sent",
                                "&cYou already sent a friend request to %player%.").replace("%player%", target.getName()))
                );
                return;
            }

            // Check max friends for both sides
            int maxFriends = plugin.getFriendManager().getMaxFriends();
            plugin.getFriendManager().getFriendCount(player.getUniqueId()).thenAccept(myCount -> {
                if (maxFriends > 0 && myCount >= maxFriends) {
                    Bukkit.getScheduler().runTask(plugin, () ->
                            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.friends-full",
                                            "&cYour friend list is full! (&e%max% max&c)")
                                    .replace("%max%", String.valueOf(maxFriends)))
                    );
                    return;
                }

                // Send the request
                Bukkit.getScheduler().runTask(plugin, () -> {
                    plugin.getRequestManager().sendFriendRequest(player.getUniqueId(), target.getUniqueId());

                    ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.request-sent",
                            "&aFriend request sent to &e%player%&a!").replace("%player%", target.getName()));

                    ChatUtil.sendFriendRequestNotification(target, player.getName());
                    ChatUtil.playSound(target, plugin.getConfig().getString("sounds.request-received",
                            "ENTITY_EXPERIENCE_ORB_PICKUP"));
                });
            });
        });
    }

    private void handleRemove(Player player, String[] args) {
        if (args.length < 2) {
            ChatUtil.sendPrefixed(player, "&cUsage: /friend remove <player>");
            return;
        }

        String targetName = args[1];
        OfflinePlayer target = getOfflinePlayer(targetName);

        if (target == null) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.player-not-found",
                    "&cPlayer &e%player% &cwas not found.").replace("%player%", targetName));
            return;
        }

        plugin.getFriendManager().areFriends(player.getUniqueId(), target.getUniqueId()).thenAccept(friends -> {
            if (!friends) {
                Bukkit.getScheduler().runTask(plugin, () ->
                        ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.not-friends",
                                "&cYou are not friends with %player%.").replace("%player%", targetName))
                );
                return;
            }

            plugin.getFriendManager().removeFriend(player.getUniqueId(), target.getUniqueId())
                    .thenRun(() -> Bukkit.getScheduler().runTask(plugin, () -> {
                        ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.friend-removed",
                                "&cYou removed &e%player% &cfrom your friends list.").replace("%player%", targetName));

                        // Notify target if online
                        Player onlineTarget = Bukkit.getPlayer(target.getUniqueId());
                        if (onlineTarget != null) {
                            ChatUtil.sendPrefixed(onlineTarget, plugin.getConfig().getString(
                                    "messages.friend-removed-notify",
                                    "&e%player% &cremoved you from their friends list."
                            ).replace("%player%", player.getName()));
                        }

                        ChatUtil.playSound(player, plugin.getConfig().getString("sounds.friend-removed",
                                "BLOCK_NOTE_BLOCK_BASS"));
                    }));
        });
    }

    private void handleAccept(Player player, String[] args) {
        if (args.length < 2) {
            ChatUtil.sendPrefixed(player, "&cUsage: /friend accept <player>");
            return;
        }

        String senderName = args[1];
        Player sender = Bukkit.getPlayer(senderName);

        if (sender == null) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.player-not-found",
                    "&cPlayer &e%player% &cwas not found.").replace("%player%", senderName));
            return;
        }

        if (!plugin.getRequestManager().hasFriendRequest(sender.getUniqueId(), player.getUniqueId())) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.no-pending-request",
                    "&cYou have no pending friend request from %player%.").replace("%player%", senderName));
            return;
        }

        // Cancel the expiry task
        plugin.getRequestManager().cancelFriendRequest(sender.getUniqueId(), player.getUniqueId());

        // Add friendship
        plugin.getFriendManager().addFriend(player.getUniqueId(), sender.getUniqueId())
                .thenRun(() -> Bukkit.getScheduler().runTask(plugin, () -> {
                    ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.request-accepted",
                            "&aYou are now friends with &e%player%&a!").replace("%player%", sender.getName()));

                    ChatUtil.sendPrefixed(sender, plugin.getConfig().getString("messages.request-accepted-notify",
                            "&e%player% &aaccepted your friend request!").replace("%player%", player.getName()));

                    ChatUtil.playSound(player, plugin.getConfig().getString("sounds.request-accepted",
                            "UI_TOAST_CHALLENGE_COMPLETE"));
                    ChatUtil.playSound(sender, plugin.getConfig().getString("sounds.request-accepted",
                            "UI_TOAST_CHALLENGE_COMPLETE"));
                }));
    }

    private void handleDeny(Player player, String[] args) {
        if (args.length < 2) {
            ChatUtil.sendPrefixed(player, "&cUsage: /friend deny <player>");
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
                        "&cPlayer &e%player% &cwas not found.").replace("%player%", senderName));
                return;
            }
            senderUUID = offline.getUniqueId();
        }

        if (!plugin.getRequestManager().hasFriendRequest(senderUUID, player.getUniqueId())) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.no-pending-request",
                    "&cYou have no pending friend request from %player%.").replace("%player%", senderName));
            return;
        }

        plugin.getRequestManager().cancelFriendRequest(senderUUID, player.getUniqueId());

        ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.request-denied",
                "&cYou denied &e%player%&c's friend request.").replace("%player%", senderName));

        if (sender != null) {
            ChatUtil.sendPrefixed(sender, plugin.getConfig().getString("messages.request-denied-notify",
                    "&e%player% &cdenied your friend request.").replace("%player%", player.getName()));
            ChatUtil.playSound(sender, plugin.getConfig().getString("sounds.request-denied",
                    "ENTITY_VILLAGER_NO"));
        }
    }

    private void handleList(Player player) {
        plugin.getFriendManager().getFriends(player.getUniqueId()).thenAccept(friends -> {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (friends.isEmpty()) {
                    ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.no-friends",
                            "&cYou have no friends yet."));
                    return;
                }

                long onlineCount = friends.stream()
                        .filter(uuid -> Bukkit.getPlayer(uuid) != null)
                        .count();

                String header = plugin.getConfig().getString("messages.friend-list-header",
                                "&8&m---&r &bFriends &7(%online%/%total% online) &8&m---")
                        .replace("%online%", String.valueOf(onlineCount))
                        .replace("%total%", String.valueOf(friends.size()));

                ChatUtil.send(player, header);

                for (UUID uuid : friends) {
                    boolean online = Bukkit.getPlayer(uuid) != null;
                    String name = plugin.getFriendManager().getPlayerName(uuid);
                    String entryKey = online ? "messages.friend-list-entry-online" : "messages.friend-list-entry-offline";
                    String entry = plugin.getConfig().getString(entryKey, online
                            ? " &a● &e%player% &7(Online)"
                            : " &7● &e%player% &7(Offline)"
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
                    "&cYou have no pending friend requests."));
            return;
        }

        ChatUtil.send(player, plugin.getConfig().getString("messages.requests-header",
                "&8&m---&r &bPending Requests &8&m---"));

        int expireSecs = plugin.getRequestManager().getExpireSeconds();
        for (UUID uuid : pending) {
            String name = plugin.getFriendManager().getPlayerName(uuid);
            String entry = plugin.getConfig().getString("messages.requests-entry",
                            " &e%player% &7(expires in &f%seconds%s&7)")
                    .replace("%player%", name)
                    .replace("%seconds%", String.valueOf(expireSecs));
            ChatUtil.send(player, entry);
        }
    }

    private void handleGUI(Player player, String[] args) {
        int page = 0;
        if (args.length >= 2) {
            try { page = Math.max(0, Integer.parseInt(args[1]) - 1); }
            catch (NumberFormatException ignored) {}
        }
        plugin.getGuiManager().openGUI(player, page);
    }

    private void handleTP(Player player, String[] args) {
        if (args.length < 2) {
            ChatUtil.sendPrefixed(player, "&cUsage: /friend tp <player>");
            return;
        }

        String targetName = args[1];
        Player target = Bukkit.getPlayer(targetName);

        if (target == null) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.player-offline",
                    "&cPlayer &e%player% &cis offline.").replace("%player%", targetName));
            return;
        }

        plugin.getFriendManager().areFriends(player.getUniqueId(), target.getUniqueId()).thenAccept(friends -> {
            if (!friends) {
                Bukkit.getScheduler().runTask(plugin, () ->
                        ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.not-friends",
                                "&cYou are not friends with %player%.").replace("%player%", targetName))
                );
                return;
            }

            if (!plugin.getSettingsManager().acceptsTeleport(target.getUniqueId())) {
                Bukkit.getScheduler().runTask(plugin, () ->
                        ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.tp-disabled",
                                "&c%player% has teleportation disabled.").replace("%player%", target.getName()))
                );
                return;
            }

            if (plugin.getRequestManager().hasTeleportRequest(player.getUniqueId(), target.getUniqueId())) {
                Bukkit.getScheduler().runTask(plugin, () ->
                        ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.tp-already-sent",
                                "&cYou already sent a teleport request to %player.").replace("%player%", target.getName()))
                );
                return;
            }

            Bukkit.getScheduler().runTask(plugin, () -> {
                plugin.getRequestManager().sendTeleportRequest(player.getUniqueId(), target.getUniqueId());
                ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.tp-request-sent",
                        "&aTeleport request sent to &e%player%&a.").replace("%player%", target.getName()));
                ChatUtil.sendTeleportRequestNotification(target, player.getName());
            });
        });
    }

    private void handleTPAccept(Player player, String[] args) {
        UUID requesterUUID;
        String requesterName;

        if (args.length >= 2) {
            Player req = Bukkit.getPlayer(args[1]);
            if (req == null) {
                ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.player-not-found",
                        "&cPlayer not found.").replace("%player%", args[1]));
                return;
            }
            requesterUUID = req.getUniqueId();
            requesterName = req.getName();
        } else {
            Optional<UUID> opt = plugin.getRequestManager().getFirstTeleportRequester(player.getUniqueId());
            if (opt.isEmpty()) {
                ChatUtil.sendPrefixed(player, "&cNo pending teleport requests.");
                return;
            }
            requesterUUID = opt.get();
            requesterName = plugin.getFriendManager().getPlayerName(requesterUUID);
        }

        if (!plugin.getRequestManager().hasTeleportRequest(requesterUUID, player.getUniqueId())) {
            ChatUtil.sendPrefixed(player, "&cNo teleport request from that player.");
            return;
        }

        plugin.getRequestManager().cancelTeleportRequest(requesterUUID, player.getUniqueId());

        Player requester = Bukkit.getPlayer(requesterUUID);
        if (requester == null) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.player-offline",
                    "&cPlayer is now offline.").replace("%player%", requesterName));
            return;
        }

        int delay = plugin.getConfig().getInt("teleport-delay", 3);
        String accepted = plugin.getConfig().getString("messages.tp-accepted",
                        "&aTeleport accepted. Teleporting in &e%seconds% &aseconds...")
                .replace("%seconds%", String.valueOf(delay));
        String notify = plugin.getConfig().getString("messages.tp-accepted-notify",
                "&e%player% &aaccepted your teleport request.").replace("%player%", player.getName());

        ChatUtil.sendPrefixed(player, "&aTeleport request accepted.");
        ChatUtil.sendPrefixed(requester, accepted);
        ChatUtil.sendPrefixed(requester, notify);

        plugin.getRequestManager().scheduleWarmup(requester, player);
    }

    private void handleTPDeny(Player player, String[] args) {
        UUID requesterUUID;
        String requesterName;

        if (args.length >= 2) {
            Player req = Bukkit.getPlayer(args[1]);
            if (req == null) {
                ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.player-not-found",
                        "&cPlayer not found.").replace("%player%", args[1]));
                return;
            }
            requesterUUID = req.getUniqueId();
            requesterName = req.getName();
        } else {
            Optional<UUID> opt = plugin.getRequestManager().getFirstTeleportRequester(player.getUniqueId());
            if (opt.isEmpty()) {
                ChatUtil.sendPrefixed(player, "&cNo pending teleport requests.");
                return;
            }
            requesterUUID = opt.get();
            requesterName = plugin.getFriendManager().getPlayerName(requesterUUID);
        }

        plugin.getRequestManager().cancelTeleportRequest(requesterUUID, player.getUniqueId());

        ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.tp-denied",
                "&cYou denied &e%player%&c's teleport request.").replace("%player%", requesterName));

        Player requester = Bukkit.getPlayer(requesterUUID);
        if (requester != null) {
            ChatUtil.sendPrefixed(requester, plugin.getConfig().getString("messages.tp-denied-notify",
                    "&e%player% &cdenied your teleport request.").replace("%player%", player.getName()));
        }
    }

    private void handleToggle(Player player, String[] args) {
        if (args.length < 2) {
            ChatUtil.sendPrefixed(player, "&cUsage: /friend toggle <requests|joinmessages|teleport|party>");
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
            case "teleport" -> {
                onKey = "messages.toggle-tp-on";
                offKey = "messages.toggle-tp-off";
            }
            case "party" -> {
                onKey = "messages.toggle-party-on";
                offKey = "messages.toggle-party-off";
            }
            default -> {
                ChatUtil.sendPrefixed(player, "&cUnknown toggle. Options: requests, joinmessages, teleport, party");
                return;
            }
        }

        boolean newVal = sm.toggleSetting(player.getUniqueId(), key);
        String msgKey = newVal ? onKey : offKey;
        ChatUtil.sendPrefixed(player, plugin.getConfig().getString(msgKey, newVal ? "&aEnabled." : "&cDisabled."));
    }

    private void handleParty(Player player, String[] args) {
        if (args.length < 2) {
            ChatUtil.sendPrefixed(player, "&cUsage: /friend party <player>");
            return;
        }

        String targetName = args[1];
        Player target = Bukkit.getPlayer(targetName);

        if (target == null) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.player-offline",
                    "&cPlayer &e%player% &cis offline.").replace("%player%", targetName));
            return;
        }

        if (!plugin.getSettingsManager().acceptsParty(target.getUniqueId())) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.party-disabled",
                    "&c%player% has party invites disabled.").replace("%player%", target.getName()));
            return;
        }

        String partyCmd = plugin.getConfig().getString("party-command", "party invite %player%")
                .replace("%player%", target.getName());

        // Strip leading slash if present — dispatchCommand does not want it
        if (partyCmd.startsWith("/")) {
            partyCmd = partyCmd.substring(1);
        }

        // Validate party-command is configured
        if (partyCmd.equals("party invite " + target.getName())) {
            // Still default value — warn the admin
            plugin.getLogger().warning("party-command in config.yml is still default. "
                    + "Set it to your party plugin's actual invite command!");
        }

        final String finalCmd = partyCmd.startsWith("/") ? partyCmd : "/" + partyCmd;
        final String finalName = target.getName();

        // Use player.chat() on next tick — player executes the command as themselves
        Bukkit.getScheduler().runTask(plugin, () -> {
            try {
                player.chat(finalCmd);
                ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.party-invite-sent",
                        "&aParty invite sent to &e%player%&a!").replace("%player%", finalName));
            } catch (Exception e) {
                ChatUtil.sendPrefixed(player,
                        "&cFailed to run party command. Set &econfig.yml party-command &ccorrectly.");
                plugin.getLogger().warning("Party command error: " + e.getMessage());
            }
        });
    }

    private void handleReload(Player player) {
        if (!player.hasPermission("advancedfriends.reload")) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.no-permission",
                    "&cYou do not have permission to do that."));
            return;
        }
        plugin.reload();
        ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.plugin-reloaded",
                "&aAdvancedFriends has been reloaded."));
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
        ChatUtil.send(player, "  <gradient:#FF8C00:#FFD700>AdvancedFriends</gradient> &8— &7Commands");
        ChatUtil.send(player, "<gradient:#FF8C00:#FFD700>&m                                        </gradient>");
        ChatUtil.send(player, "  &8<> &7= Required &8| &8[] &7= Optional");
        ChatUtil.send(player, "");
        // Friends
        ChatUtil.send(player, "  &#FF8C00/friend add &8<&7player&8>       &f» &7Send a friend request");
        ChatUtil.send(player, "  &#FF8C00/friend remove &8<&7player&8>    &f» &7Remove a friend");
        ChatUtil.send(player, "  &#FF8C00/friend accept &8<&7player&8>    &f» &7Accept a request");
        ChatUtil.send(player, "  &#FF8C00/friend deny &8<&7player&8>      &f» &7Deny a request");
        ChatUtil.send(player, "  &#FF8C00/friend list                 &f» &7List all friends");
        ChatUtil.send(player, "  &#FF8C00/friend requests             &f» &7View pending requests");
        ChatUtil.send(player, "  &#FF8C00/friend gui                  &f» &7Open friends GUI");
        ChatUtil.send(player, "  &#FF8C00/friend tp &8<&7player&8>        &f» &7Teleport request");
        ChatUtil.send(player, "  &#FF8C00/fmsg &8<&7player&8> &8<&7msg&8>     &f» &7Message a friend");
        ChatUtil.send(player, "  &#FF8C00/friend toggle &8<&7setting&8>   &f» &7Toggle a setting");
        ChatUtil.send(player, "");
        // Party
        ChatUtil.send(player, "  &#FFD700/friend party               &f» &7Party system help");
        ChatUtil.send(player, "  &#FFD700/friend party create        &f» &7Create a party");
        ChatUtil.send(player, "  &#FFD700/friend party invite &8<&7p&8>   &f» &7Invite a player");
        ChatUtil.send(player, "  &#FFD700/friend party chat &8<&7msg&8>   &f» &7Party chat");
        ChatUtil.send(player, "  &#FFD700/friend party chat always   &f» &7Always-on party chat");
        ChatUtil.send(player, "  &#FFD700/friend party chat disable  &f» &7Disable always-on chat");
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
                    "gui", "tp", "toggle", "party", "reload"
            );
            return filterStart(subs, args[0]);
        }

        if (args.length == 2) {
            switch (args[0].toLowerCase()) {
                case "add", "remove", "accept", "deny", "tp" -> {
                    return Bukkit.getOnlinePlayers().stream()
                            .map(Player::getName)
                            .filter(n -> n.toLowerCase().startsWith(args[1].toLowerCase()))
                            .collect(Collectors.toList());
                }
                case "toggle" -> {
                    return filterStart(Arrays.asList("requests", "joinmessages", "teleport", "party"), args[1]);
                }
                case "party" -> {
                    return filterStart(Arrays.asList(
                            "create", "invite", "accept", "decline", "kick",
                            "leave", "disband", "list", "chat"), args[1]);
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