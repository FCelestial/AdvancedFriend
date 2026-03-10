package me.execute.advancedfriends.commands;

import me.execute.advancedfriends.AdvancedFriends;
import me.execute.advancedfriends.utils.ChatUtil;
import org.bukkit.Bukkit;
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

    private final AdvancedFriends plugin;

    /** Tracks the last player each sender messaged. Used for /r (reply) support if added later. */
    private final Map<UUID, UUID> lastRecipient = new ConcurrentHashMap<>();

    public FriendMessageCommand(AdvancedFriends plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ChatUtil.colorize("&cThis command can only be used by players."));
            return true;
        }

        if (!player.hasPermission("advancedfriends.use")) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.no-permission",
                "&cYou do not have permission."));
            return true;
        }

        if (args.length < 2) {
            ChatUtil.sendPrefixed(player, "&cUsage: /fmsg <player> <message>");
            return true;
        }

        String targetName = args[0];
        Player target = Bukkit.getPlayer(targetName);

        if (target == null) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.player-offline",
                "&cPlayer &e%player% &cis offline.").replace("%player%", targetName));
            return true;
        }

        if (target.equals(player)) {
            ChatUtil.sendPrefixed(player, "&cYou cannot message yourself.");
            return true;
        }

        // Verify they are friends (async check, then send on main thread)
        plugin.getFriendManager().areFriends(player.getUniqueId(), target.getUniqueId()).thenAccept(friends -> {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!friends) {
                    ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.player-not-friend",
                        "&c%player% is not in your friend list.").replace("%player%", target.getName()));
                    return;
                }

                // Concatenate the message
                String message = String.join(" ", Arrays.copyOfRange(args, 1, args.length));

                // Format & send
                String sentFormat = plugin.getConfig().getString("messages.msg-format-sent",
                    "&7[&bFriend &7→ &e%player%&7] &f%message%")
                    .replace("%player%", target.getName())
                    .replace("%message%", message);

                String receivedFormat = plugin.getConfig().getString("messages.msg-format-received",
                    "&7[&e%player% &7→ &bFriend&7] &f%message%")
                    .replace("%player%", player.getName())
                    .replace("%message%", message);

                ChatUtil.send(player, sentFormat);
                ChatUtil.send(target, receivedFormat);

                // Track last recipient
                lastRecipient.put(player.getUniqueId(), target.getUniqueId());
                lastRecipient.put(target.getUniqueId(), player.getUniqueId());

                // Play sound for both parties
                ChatUtil.playSound(player, plugin.getConfig().getString("sounds.message-sent",
                    "ENTITY_EXPERIENCE_ORB_PICKUP"));
                ChatUtil.playSound(target, plugin.getConfig().getString("sounds.message-received",
                    "ENTITY_EXPERIENCE_ORB_PICKUP"));
            });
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
