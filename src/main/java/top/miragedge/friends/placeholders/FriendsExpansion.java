package top.miragedge.friends.placeholders;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import top.miragedge.friends.MiragEdgeFriends;
import top.miragedge.friends.managers.FriendManager;
import top.miragedge.friends.managers.IntimacyManager;
import top.miragedge.friends.managers.BirthdayManager;
import top.miragedge.friends.managers.BlacklistManager;
import top.miragedge.friends.managers.FriendGroupManager;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;

/**
 * Registers PlaceholderAPI placeholders for MiragEdgeFriends.
 *
 * Available placeholders:
 *   %miragedgefriends_friends%            — total friend count
 *   %miragedgefriends_online_friends%     — number of online friends
 *   %miragedgefriends_intimacy_top%       — highest intimacy level among all friends
 *   %miragedgefriends_birthday_date%      — player's birthday date (MM-DD), empty if unset
 *   %miragedgefriends_is_birthday%        — whether today is the player's birthday (true/false)
 *   %miragedgefriends_blacklist_count%    — number of blacklisted players
 *   %miragedgefriends_group_<name>%       — number of friends in a specific group (dynamic)
 */
public class FriendsExpansion extends PlaceholderExpansion {

    private final MiragEdgeFriends plugin;
    private final FriendManager friendManager;
    private final IntimacyManager intimacyManager;
    private final BirthdayManager birthdayManager;
    private final BlacklistManager blacklistManager;
    private final FriendGroupManager friendGroupManager;

    public FriendsExpansion(MiragEdgeFriends plugin, FriendManager friendManager,
                            IntimacyManager intimacyManager, BirthdayManager birthdayManager,
                            BlacklistManager blacklistManager, FriendGroupManager friendGroupManager) {
        this.plugin               = plugin;
        this.friendManager        = friendManager;
        this.intimacyManager      = intimacyManager;
        this.birthdayManager      = birthdayManager;
        this.blacklistManager     = blacklistManager;
        this.friendGroupManager   = friendGroupManager;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "miragedgefriends";
    }

    @Override
    public @NotNull String getAuthor() {
        return "MiragEdge";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getDescription().getVersion();
    }

    @Override
    public boolean persist() {
        // Keep this expansion registered after /papi reload
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, @NotNull String params) {
        if (player == null) return "0";

        UUID uuid = player.getUniqueId();

        switch (params.toLowerCase()) {
            case "friends" -> {
                // Non-blocking: if cache is loaded, returns immediately; otherwise returns 0
                Integer val = friendManager.getFriendCount(uuid).getNow(0);
                return String.valueOf(val);
            }
            case "online_friends" -> {
                Integer val = friendManager.getOnlineFriendCount(uuid).getNow(0);
                return String.valueOf(val);
            }
            case "intimacy_top" -> {
                return String.valueOf(getTopIntimacyLevelNonBlocking(uuid));
            }
            case "birthday_date" -> {
                String date = birthdayManager.getBirthday(uuid).getNow(null);
                return date != null ? date : "";
            }
            case "is_birthday" -> {
                Boolean isToday = birthdayManager.isBirthdayToday(uuid).getNow(false);
                return String.valueOf(isToday);
            }
            case "blacklist_count" -> {
                Integer val = blacklistManager.getBlockCount(uuid).getNow(0);
                return String.valueOf(val);
            }
            default -> { /* fall through to dynamic group placeholder */ }
        }

        // Dynamic placeholder: group_<name> — e.g. %miragedgefriends_group_default%
        String lower = params.toLowerCase();
        if (lower.startsWith("group_")) {
            String groupName = lower.substring("group_".length());
            if (groupName.isEmpty()) return "0";
            List<UUID> members = friendGroupManager.getGroupMembers(uuid, groupName).getNow(null);
            return String.valueOf(members != null ? members.size() : 0);
        }

        return null;
    }

    /**
     * Non-blocking version of getTopIntimacyLevel.
     * Returns the cache value if available, otherwise 0 (cache will be loaded asynchronously).
     */
    private int getTopIntimacyLevelNonBlocking(UUID uuid) {
        var friends = friendManager.getFriends(uuid).getNow(null);
        if (friends == null || friends.isEmpty()) return 0;

        var intimacies = intimacyManager.getIntimacies(uuid).getNow(null);
        if (intimacies == null) return 0;

        int maxLevel = 0;
        for (UUID friendUUID : friends) {
            int intimacy = intimacies.getOrDefault(friendUUID, 0);
            int level = intimacyManager.getIntimacyLevel(intimacy);
            if (level > maxLevel) {
                maxLevel = level;
            }
        }
        return maxLevel;
    }
}