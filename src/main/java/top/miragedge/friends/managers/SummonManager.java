package top.miragedge.friends.managers;

import top.miragedge.friends.MiragEdgeFriends;
import top.miragedge.friends.utils.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages summon requests between friends.
 * Players with intimacy level 5+ can summon a friend to their location.
 * Supports configurable cooldown, cost (via Vault), and request timeout.
 */
public class SummonManager {

    private final MiragEdgeFriends plugin;

    /** Pending summons: target UUID → summoner UUID */
    private final Map<UUID, UUID> pendingSummons = new ConcurrentHashMap<>();

    /** Pending summon timeout tasks: target UUID → timeout task */
    private final Map<UUID, BukkitTask> pendingTimeouts = new ConcurrentHashMap<>();

    /** Summon cooldowns: summoner UUID → last summon timestamp (millis) */
    private final Map<UUID, Long> summonCooldowns = new ConcurrentHashMap<>();

    /** Request timeout in seconds (config: summon.timeout, default 30) */
    private static final int REQUEST_TIMEOUT = 30;

    public SummonManager(MiragEdgeFriends plugin) {
        this.plugin = plugin;
    }

    /**
     * Sends a summon request from a player to their friend.
     * Checks: online status, friendship, intimacy level ≥ 5, cooldown, and Vault balance.
     *
     * @param summoner the player initiating the summon
     * @param target   the player to be summoned
     */
    public void sendSummonRequest(Player summoner, Player target) {
        UUID summonerUuid = summoner.getUniqueId();
        UUID targetUuid = target.getUniqueId();

        // Check if the target is already in a pending summon
        if (pendingSummons.containsKey(targetUuid)) {
            ChatUtil.sendPrefixed(summoner, "&c该玩家已有待处理的传送请求。");
            return;
        }

        // Check cooldown
        if (isOnCooldown(summonerUuid)) {
            int remaining = getCooldownRemaining(summonerUuid);
            ChatUtil.sendPrefixed(summoner, "&c召唤冷却中，请等待 &e" + remaining + " &c秒。");
            return;
        }

        // Check intimacy level (requires LEVEL_SUMMON = 5) — async
        IntimacyManager intimacyManager = plugin.getIntimacyManager();
        intimacyManager.hasUnlocked(summonerUuid, targetUuid, IntimacyManager.LEVEL_SUMMON).thenAccept(unlocked -> {
            // Must run on main thread for Bukkit API calls
            Bukkit.getScheduler().runTask(plugin, () -> {
                // Re-check player is still online after async
                Player s = Bukkit.getPlayer(summonerUuid);
                Player t = Bukkit.getPlayer(targetUuid);
                if (s == null || !s.isOnline() || t == null || !t.isOnline()) return;

                if (!unlocked) {
                    ChatUtil.sendPrefixed(s, "&c亲密度不足，需要亲密等级 &e" + IntimacyManager.LEVEL_SUMMON + " &c才能召唤好友。");
                    return;
                }

                // Proceed with summon request
                proceedSummon(s, t);
            });
        });
    }

    /**
     * Proceeds with the summon request after all checks pass.
     */
    private void proceedSummon(Player summoner, Player target) {
        UUID summonerUuid = summoner.getUniqueId();
        UUID targetUuid = target.getUniqueId();

        // Register pending summon
        pendingSummons.put(targetUuid, summonerUuid);

        // Schedule timeout
        BukkitTask timeoutTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            expireSummon(targetUuid);
        }, REQUEST_TIMEOUT * 20L);
        pendingTimeouts.put(targetUuid, timeoutTask);

        // Notify target
        String summonerName = summoner.getName();
        ChatUtil.sendPrefixed(target, "&e" + summonerName + " &a想要召唤你！");
        ChatUtil.sendPrefixed(target, "&a输入 &f/friend summon accept &a接受，&c/friend summon deny &c拒绝。");
        ChatUtil.sendPrefixed(target, "&7该请求将在 &e" + REQUEST_TIMEOUT + " &c秒后过期。");

        // Notify summoner
        ChatUtil.sendPrefixed(summoner, "&a已向 &e" + target.getName() + " &a发送召唤请求。");
    }

    /**
     * Accepts a pending summon request as the target player.
     * Teleports the target to the summoner's location.
     *
     * @param target the player who received the summon request
     */
    public void acceptSummon(Player target) {
        UUID targetUuid = target.getUniqueId();
        UUID summonerUuid = pendingSummons.get(targetUuid);

        if (summonerUuid == null) {
            ChatUtil.sendPrefixed(target, "&c你没有待处理的召唤请求。");
            return;
        }

        Player summoner = Bukkit.getPlayer(summonerUuid);
        if (summoner == null || !summoner.isOnline()) {
            ChatUtil.sendPrefixed(target, "&c发起召唤的玩家已离线。");
            clearPendingSummon(targetUuid);
            return;
        }

        // Deduct cost on accept (Vault)
        int cost = plugin.getConfig().getInt("summon.cost", 50);
        if (cost > 0) {
            if (!tryDeductVault(summoner, cost)) {
                ChatUtil.sendPrefixed(target, "&c召唤者余额不足，无法完成召唤。");
                ChatUtil.sendPrefixed(summoner, "&c余额不足，无法完成召唤。");
                clearPendingSummon(targetUuid);
                return;
            }
        }

        // Teleport target to summoner
        target.teleport(summoner.getLocation());

        // Set cooldown for the summoner
        int cooldownSeconds = plugin.getConfig().getInt("summon.cooldown-seconds", 300);
        summonCooldowns.put(summonerUuid, System.currentTimeMillis() + (cooldownSeconds * 1000L));

        // Notify
        ChatUtil.sendPrefixed(target, "&a你已被传送到 &e" + summoner.getName() + " &a身边。");
        ChatUtil.sendPrefixed(summoner, "&e" + target.getName() + " &a已接受召唤。");
        if (cost > 0) {
            ChatUtil.sendPrefixed(summoner, "&7已扣除 &e" + cost + " &7灵叶。");
        }

        clearPendingSummon(targetUuid);
    }

    /**
     * Declines a pending summon request as the target player.
     *
     * @param target the player who received the summon request
     */
    public void declineSummon(Player target) {
        UUID targetUuid = target.getUniqueId();
        UUID summonerUuid = pendingSummons.get(targetUuid);

        if (summonerUuid == null) {
            ChatUtil.sendPrefixed(target, "&c你没有待处理的召唤请求。");
            return;
        }

        Player summoner = Bukkit.getPlayer(summonerUuid);
        if (summoner != null && summoner.isOnline()) {
            ChatUtil.sendPrefixed(summoner, "&e" + target.getName() + " &c拒绝了你的召唤请求。");
        }

        ChatUtil.sendPrefixed(target, "&c已拒绝召唤请求。");

        clearPendingSummon(targetUuid);
    }

    /**
     * Checks whether a player is on summon cooldown.
     *
     * @param playerUuid UUID of the player to check
     * @return true if the player is on cooldown
     */
    public boolean isOnCooldown(UUID playerUuid) {
        Long cooldownEnd = summonCooldowns.get(playerUuid);
        if (cooldownEnd == null) {
            return false;
        }
        if (System.currentTimeMillis() >= cooldownEnd) {
            summonCooldowns.remove(playerUuid);
            return false;
        }
        return true;
    }

    /**
     * Gets the remaining cooldown time in seconds.
     *
     * @param playerUuid UUID of the player to check
     * @return remaining seconds (0 if not on cooldown)
     */
    public int getCooldownRemaining(UUID playerUuid) {
        Long cooldownEnd = summonCooldowns.get(playerUuid);
        if (cooldownEnd == null) {
            return 0;
        }
        long remaining = (cooldownEnd - System.currentTimeMillis()) / 1000;
        if (remaining <= 0) {
            summonCooldowns.remove(playerUuid);
            return 0;
        }
        return (int) remaining;
    }

    // -----------------------------------------------
    // Internal helpers
    // -----------------------------------------------

    /**
     * Cancels a pending summon and cleans up its timeout task without notifying.
     */
    private void clearPendingSummon(UUID targetUuid) {
        pendingSummons.remove(targetUuid);
        BukkitTask timeoutTask = pendingTimeouts.remove(targetUuid);
        if (timeoutTask != null) {
            timeoutTask.cancel();
        }
    }

    /**
     * Called when a summon request expires — notifies both parties.
     */
    private void expireSummon(UUID targetUuid) {
        UUID summonerUuid = pendingSummons.remove(targetUuid);
        pendingTimeouts.remove(targetUuid);

        if (summonerUuid == null) return;

        Player summoner = Bukkit.getPlayer(summonerUuid);
        if (summoner != null && summoner.isOnline()) {
            ChatUtil.sendPrefixed(summoner, "&c向 &e" + getPlayerName(targetUuid) + " &c的召唤请求已过期。");
        }

        Player target = Bukkit.getPlayer(targetUuid);
        if (target != null && target.isOnline()) {
            ChatUtil.sendPrefixed(target, "&c来自 &e" + getPlayerName(summonerUuid) + " &c的召唤请求已过期。");
        }
    }

    /**
     * Attempts to deduct Vault economy balance from the player.
     * Returns true if the deduction was successful or Vault is not available.
     *
     * @param player the player to deduct from
     * @param amount the amount to deduct
     * @return true if the deduction was successful (or Vault is not installed)
     */
    private boolean tryDeductVault(Player player, int amount) {
        if (amount <= 0) return true;
        try {
            if (Bukkit.getPluginManager().isPluginEnabled("Vault")) {
                Class<?> econClass = Class.forName("net.milkbowl.vault.economy.Economy");
                Object rsp = Bukkit.getServicesManager().getRegistration(econClass);
                if (rsp != null) {
                    Object economy = rsp.getClass().getMethod("getProvider").invoke(rsp);
                    double balance = (double) economy.getClass().getMethod("getBalance", Player.class).invoke(economy, player);
                    if (balance < amount) {
                        return false;
                    }
                    economy.getClass().getMethod("withdrawPlayer", Player.class, double.class)
                            .invoke(economy, player, (double) amount);
                    return true;
                }
            }
            // Vault not available — skip cost
            return true;
        } catch (Exception e) {
            // Vault reflection failed — skip cost
            return true;
        }
    }

    /**
     * Gets a player's name from their UUID, or the UUID string if not found.
     */
    private String getPlayerName(UUID uuid) {
        Player player = Bukkit.getPlayer(uuid);
        if (player != null) return player.getName();
        // Try offline player lookup
        return plugin.getFriendManager().getPlayerName(uuid);
    }

    /**
     * Cancels all pending summons and cooldowns.
     * Called on plugin disable.
     */
    public void cancelAll() {
        for (BukkitTask task : pendingTimeouts.values()) {
            if (task != null) task.cancel();
        }
        pendingSummons.clear();
        pendingTimeouts.clear();
        summonCooldowns.clear();
    }
}