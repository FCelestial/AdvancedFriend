package me.execute.advancedfriends.placeholders;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import me.execute.advancedfriends.AdvancedFriends;
import me.execute.advancedfriends.managers.FriendManager;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

import java.util.concurrent.ExecutionException;

/**
 * Registers PlaceholderAPI placeholders for AdvancedFriends.
 *
 * Available placeholders:
 *   %advancedfriends_friends%        — total friend count
 *   %advancedfriends_online_friends% — number of online friends
 */
public class FriendsExpansion extends PlaceholderExpansion {

    private final AdvancedFriends plugin;
    private final FriendManager friendManager;

    public FriendsExpansion(AdvancedFriends plugin, FriendManager friendManager) {
        this.plugin        = plugin;
        this.friendManager = friendManager;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "advancedfriends";
    }

    @Override
    public @NotNull String getAuthor() {
        return "execute";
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

        switch (params.toLowerCase()) {
            case "friends" -> {
                try {
                    return String.valueOf(friendManager.getFriendCount(player.getUniqueId()).get());
                } catch (InterruptedException | ExecutionException e) {
                    Thread.currentThread().interrupt();
                    return "0";
                }
            }
            case "online_friends" -> {
                try {
                    return String.valueOf(friendManager.getOnlineFriendCount(player.getUniqueId()).get());
                } catch (InterruptedException | ExecutionException e) {
                    Thread.currentThread().interrupt();
                    return "0";
                }
            }
            default -> { return null; }
        }
    }
}
