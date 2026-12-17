package top.miragedge.friends.managers;

import top.miragedge.friends.MiragEdgeFriends;
import top.miragedge.friends.storage.Database;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;

/**
 * Manages player birthdays.
 * Supports birthday checking at startup and periodic reminders.
 * Birthdays are stored in MM-DD or YYYY-MM-DD format.
 */
public class BirthdayManager {

    private final MiragEdgeFriends plugin;
    private final Database database;

    private static final DateTimeFormatter MONTH_DAY_FORMATTER = DateTimeFormatter.ofPattern("MM-dd");

    public BirthdayManager(MiragEdgeFriends plugin, Database database) {
        this.plugin = plugin;
        this.database = database;
    }

    /**
     * Sets a player's birthday.
     *
     * @param playerUUID UUID of the player
     * @param birthDate  the birthday date string (MM-DD or YYYY-MM-DD format)
     * @return CompletableFuture that completes when the operation finishes
     */
    public CompletableFuture<Void> setBirthday(UUID playerUUID, String birthDate) {
        return database.setBirthday(playerUUID, birthDate);
    }

    /**
     * Gets a player's birthday.
     *
     * @param playerUUID UUID of the player
     * @return CompletableFuture resolving to the birthday date string, or null if not set
     */
    public CompletableFuture<String> getBirthday(UUID playerUUID) {
        return database.getBirthday(playerUUID);
    }

    /**
     * Removes a player's birthday.
     *
     * @param playerUUID UUID of the player
     * @return CompletableFuture that completes when the operation finishes
     */
    public CompletableFuture<Void> removeBirthday(UUID playerUUID) {
        return database.removeBirthday(playerUUID);
    }

    /**
     * Checks if today is the player's birthday.
     *
     * @param playerUUID UUID of the player
     * @return CompletableFuture resolving to true if today is their birthday
     */
    public CompletableFuture<Boolean> isBirthdayToday(UUID playerUUID) {
        String today = LocalDate.now().format(MONTH_DAY_FORMATTER);
        return database.getBirthday(playerUUID).thenApply(birthDate -> {
            if (birthDate == null) return false;
            // Support both MM-DD and YYYY-MM-DD formats
            if (birthDate.length() > 5) {
                return birthDate.endsWith(today);
            }
            return birthDate.equals(today);
        });
    }

    /**
     * Gets all players whose birthday is today.
     *
     * @return CompletableFuture resolving to a list of player UUIDs whose birthday is today
     */
    public CompletableFuture<List<UUID>> getTodaysBirthdayPlayers() {
        String today = LocalDate.now().format(MONTH_DAY_FORMATTER);
        return database.getTodaysBirthdays(today);
    }

    /**
     * Checks for birthdays and sends notifications.
     * Should be called on plugin startup and periodically.
     * This runs the check asynchronously and broadcasts on the main thread.
     */
    public void checkBirthdays() {
        getTodaysBirthdayPlayers().thenAccept(players -> {
            if (players.isEmpty()) return;

            boolean broadcastEnabled = plugin.getConfig().getBoolean("birthday.broadcast", true);
            String birthdayMessage = plugin.getConfig().getString("birthday.message",
                "<gradient:#FF69B4:#FF1493>今天是 %player% 的生日！祝 %player% 生日快乐！</gradient>");

            for (UUID uuid : players) {
                if (broadcastEnabled) {
                    String playerName = resolvePlayerName(uuid);
                    String message = birthdayMessage.replace("%player%", playerName);
                    String finalMessage = message;

                    Bukkit.getScheduler().runTask(plugin, () -> {
                        Bukkit.broadcastMessage(plugin.getConfig().getString("messages.prefix", "") + " " + finalMessage);
                    });
                }
            }
        }).exceptionally(ex -> {
            plugin.getLogger().log(Level.WARNING, "Error checking birthdays.", ex);
            return null;
        });
    }

    /**
     * Starts the periodic birthday check task.
     * Checks every hour if there are any birthdays today.
     */
    public void startBirthdayCheckTask() {
        // Check every hour (20 ticks * 60 seconds * 60 minutes = 72000 ticks, but we use 7200 for testing)
        long interval = plugin.getConfig().getLong("birthday.check-interval", 72000L);
        if (interval < 1200L) {
            interval = 72000L; // Default to 1 hour if too low
        }

        new BukkitRunnable() {
            @Override
            public void run() {
                checkBirthdays();
            }
        }.runTaskTimerAsynchronously(plugin, interval, interval);
    }

    /**
     * Resolves a player name from UUID using Bukkit's API.
     */
    private String resolvePlayerName(UUID uuid) {
        Player online = Bukkit.getPlayer(uuid);
        if (online != null) return online.getName();

        var offline = Bukkit.getOfflinePlayer(uuid);
        String name = offline.getName();
        return name != null ? name : "Unknown";
    }
}