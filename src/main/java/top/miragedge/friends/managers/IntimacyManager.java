package top.miragedge.friends.managers;

import top.miragedge.friends.MiragEdgeFriends;
import top.miragedge.friends.storage.Database;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages intimacy (亲密度) between friends.
 * Intimacy values are stored per-direction (player→friend) in the friends table.
 * Includes daily caps, level thresholds, and an in-memory cache.
 */
public class IntimacyManager {

    private final MiragEdgeFriends plugin;
    private final Database database;

    /**
     * In-memory cache: playerUUID → (friendUUID → intimacy value).
     * Populated lazily on first access and kept up-to-date on mutations.
     */
    private final Map<UUID, Map<UUID, Integer>> intimacyCache = new ConcurrentHashMap<>();

    /**
     * Maximum intimacy value per level.
     */
    private static final int[] LEVEL_THRESHOLDS = {
        0,    // Level 0 (default)
        100,  // Level 1
        300,  // Level 2
        600,  // Level 3
        1000, // Level 4
        1500, // Level 5
        2100, // Level 6
        2800, // Level 7
        3600, // Level 8
        4500, // Level 9
        5500  // Level 10
    };

    /**
     * 功能解锁所需亲密度等级。
     */
    public static final int LEVEL_OFFLINE_MSG = 3;
    public static final int LEVEL_SUMMON = 5;
    public static final int LEVEL_LOCATION = 7;
    public static final int LEVEL_TITLE = 10;

    private static final String[] LEVEL_NAMES = {
        "§7素不相识",     // Level 0
        "§f初识",         // Level 1
        "§a点头之交",     // Level 2
        "§a泛泛之交",     // Level 3
        "§e熟悉好友",     // Level 4
        "§e亲密伙伴",     // Level 5
        "§6至交好友",     // Level 6
        "§6莫逆之交",     // Level 7
        "§c生死之交",     // Level 8
        "§d挚友",         // Level 9
        "§6§l灵魂伴侣"    // Level 10
    };

    /**
     * Tracks daily intimacy additions per player→friend pair.
     * Key: "playerUUID:friendUUID", Value: amount added today (reset daily).
     * Used to enforce per-day caps.
     */
    private final Map<String, Integer> dailyAdditions = new ConcurrentHashMap<>();

    /**
     * The day (epoch day) the dailyAdditions map was last reset.
     */
    private long lastResetDay = 0;

    public IntimacyManager(MiragEdgeFriends plugin, Database database) {
        this.plugin = plugin;
        this.database = database;
    }

    /**
     * Gets the intimacy value between two players.
     * Uses the in-memory cache if available, otherwise falls back to database.
     *
     * @param playerUUID UUID of the player
     * @param friendUUID UUID of the friend
     * @return CompletableFuture resolving to the intimacy value
     */
    public CompletableFuture<Integer> getIntimacy(UUID playerUUID, UUID friendUUID) {
        Map<UUID, Integer> playerCache = intimacyCache.get(playerUUID);
        if (playerCache != null) {
            Integer value = playerCache.get(friendUUID);
            if (value != null) {
                return CompletableFuture.completedFuture(value);
            }
        }
        return database.getIntimacy(playerUUID, friendUUID).thenApply(value -> {
            intimacyCache.computeIfAbsent(playerUUID, k -> new ConcurrentHashMap<>())
                .put(friendUUID, value);
            return value;
        });
    }

    /**
     * Sets the intimacy value between two players, updating both cache and database.
     *
     * @param playerUUID UUID of the player
     * @param friendUUID UUID of the friend
     * @param value      the intimacy value to set
     * @return CompletableFuture that completes when the operation finishes
     */
    public CompletableFuture<Void> setIntimacy(UUID playerUUID, UUID friendUUID, int value) {
        intimacyCache.computeIfAbsent(playerUUID, k -> new ConcurrentHashMap<>())
            .put(friendUUID, value);
        return database.setIntimacy(playerUUID, friendUUID, value);
    }

    /**
     * Adds intimacy value between two players, respecting the daily cap.
     *
     * @param playerUUID UUID of the player
     * @param friendUUID UUID of the friend
     * @param amount     amount of intimacy to add
     * @return CompletableFuture resolving to the new intimacy value, or -1 if daily cap was exceeded
     */
    public CompletableFuture<Integer> addIntimacy(UUID playerUUID, UUID friendUUID, int amount) {
        int dailyCap = plugin.getConfig().getInt("intimacy.daily-cap", 50);
        if (dailyCap <= 0) {
            dailyCap = 50;
        }

        // Check daily cap
        String key = playerUUID.toString() + ":" + friendUUID.toString();
        int addedToday = getDailyAdded(key);
        if (addedToday + amount > dailyCap) {
            // Cap exceeded — add as much as we can
            int allowed = dailyCap - addedToday;
            if (allowed <= 0) {
                return CompletableFuture.completedFuture(-1);
            }
            amount = allowed;
        }

        final int finalAmount = amount;
        trackDailyAddition(key, finalAmount);

        // Use atomic DB increment to avoid lost-update race condition
        return database.addIntimacyAtomic(playerUUID, friendUUID, finalAmount)
            .thenCompose(v -> {
                // Update cache after successful DB write
                intimacyCache.computeIfAbsent(playerUUID, k -> new ConcurrentHashMap<>())
                    .merge(friendUUID, finalAmount, Integer::sum);
                // Return the new value by reading from cache
                int newVal = intimacyCache.get(playerUUID).get(friendUUID);
                return CompletableFuture.completedFuture(newVal);
            });
    }

    /**
     * Gets all intimacy values for a player's friends in a single batch query.
     * Results are cached in the in-memory cache.
     *
     * @param playerUUID UUID of the player
     * @return CompletableFuture resolving to a map of friend UUID → intimacy value
     */
    public CompletableFuture<Map<UUID, Integer>> getIntimacies(UUID playerUUID) {
        // If fully cached, return immediately
        Map<UUID, Integer> cached = intimacyCache.get(playerUUID);
        if (cached != null && !cached.isEmpty()) {
            return CompletableFuture.completedFuture(new ConcurrentHashMap<>(cached));
        }
        return database.getIntimacies(playerUUID).thenApply(result -> {
            intimacyCache.put(playerUUID, new ConcurrentHashMap<>(result));
            return result;
        });
    }

    /**
     * Gets the intimacy level (1-10) for a given intimacy value.
     *
     * @param intimacy the intimacy value
     * @return level from 0 to 10
     */
    public int getIntimacyLevel(int intimacy) {
        for (int i = LEVEL_THRESHOLDS.length - 1; i >= 0; i--) {
            if (intimacy >= LEVEL_THRESHOLDS[i]) {
                return i;
            }
        }
        return 0;
    }

    /**
     * Gets the Chinese name for an intimacy level.
     *
     * @param level the intimacy level (0-10)
     * @return the level name string
     */
    public String getIntimacyLevelName(int level) {
        if (level < 0) level = 0;
        if (level >= LEVEL_NAMES.length) level = LEVEL_NAMES.length - 1;
        return LEVEL_NAMES[level];
    }

    /**
     * Gets the intimacy level display string for a given intimacy value.
     * Convenience method combining getIntimacyLevel and getIntimacyLevelName.
     *
     * @param intimacy the intimacy value
     * @return formatted level name
     */
    public String getLevelDisplay(int intimacy) {
        int level = getIntimacyLevel(intimacy);
        return getIntimacyLevelName(level);
    }

    /**
     * 检查玩家是否已达到指定功能所需的亲密度等级。
     *
     * @param playerUUID    玩家 UUID
     * @param friendUUID    好友 UUID
     * @param requiredLevel 所需亲密度等级
     * @return CompletableFuture 解析到是否已解锁
     */
    public CompletableFuture<Boolean> hasUnlocked(UUID playerUUID, UUID friendUUID, int requiredLevel) {
        return getIntimacy(playerUUID, friendUUID).thenApply(intimacy -> {
            int level = getIntimacyLevel(intimacy);
            return level >= requiredLevel;
        });
    }

    /**
     * 返回指定功能所需的亲密度等级提示信息。
     *
     * @param requiredLevel 所需亲密度等级
     * @return 提示字符串，如 "需要亲密等级 5 解锁"
     */
    public String getRequiredLevelMessage(int requiredLevel) {
        return "需要亲密等级 " + requiredLevel + " 解锁";
    }

    /**
     * Evicts a player's intimacy cache.
     * Should be called when a player quits.
     *
     * @param playerUUID UUID of the player
     */
    public void unloadPlayer(UUID playerUUID) {
        intimacyCache.remove(playerUUID);
    }

    // -----------------------------------------------
    // Daily cap tracking
    // -----------------------------------------------

    /**
     * Gets the amount of intimacy added today for the given key.
     * Automatically resets the daily tracking if the day has changed.
     */
    private int getDailyAdded(String key) {
        checkDayReset();
        return dailyAdditions.getOrDefault(key, 0);
    }

    /**
     * Records an intimacy addition for daily tracking.
     */
    private void trackDailyAddition(String key, int amount) {
        checkDayReset();
        dailyAdditions.merge(key, amount, Integer::sum);
    }

    /**
     * Resets daily tracking if the calendar day has changed.
     */
    private void checkDayReset() {
        long currentDay = System.currentTimeMillis() / 86400000L;
        if (currentDay != lastResetDay) {
            dailyAdditions.clear();
            lastResetDay = currentDay;
        }
    }

    /**
     * Gets the progress towards the next intimacy level as a percentage.
     *
     * @param intimacy the current intimacy value
     * @return progress percentage (0.0 - 1.0)
     */
    public double getLevelProgress(int intimacy) {
        int level = getIntimacyLevel(intimacy);
        if (level >= LEVEL_THRESHOLDS.length - 1) {
            return 1.0;
        }
        int currentThreshold = LEVEL_THRESHOLDS[level];
        int nextThreshold = LEVEL_THRESHOLDS[level + 1];
        int range = nextThreshold - currentThreshold;
        if (range <= 0) return 1.0;
        return (double) (intimacy - currentThreshold) / range;
    }

    /**
     * Gets the next intimacy level threshold for the current level.
     *
     * @param intimacy the current intimacy value
     * @return the intimacy value needed to reach the next level
     */
    public int getNextLevelThreshold(int intimacy) {
        int level = getIntimacyLevel(intimacy);
        if (level >= LEVEL_THRESHOLDS.length - 1) {
            return LEVEL_THRESHOLDS[LEVEL_THRESHOLDS.length - 1];
        }
        return LEVEL_THRESHOLDS[level + 1];
    }
}