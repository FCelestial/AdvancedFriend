package me.execute.advancedfriends.party;

import me.execute.advancedfriends.AdvancedFriends;
import me.execute.advancedfriends.utils.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages all active parties and pending invite expiry tasks.
 *
 * Terminology:
 *   party       — the Party object
 *   partyMap    — UUID → Party the player is IN
 *   inviteMap   — UUID (invitee) → Party they were invited to
 *   alwaysChat  — UUID set of players with party chat always-on
 */
public class PartyManager {

    private final AdvancedFriends plugin;

    /** Maps every member UUID → their Party */
    private final Map<UUID, Party> partyMap = new ConcurrentHashMap<>();

    /** Pending invite expiry tasks: invitee UUID → task */
    private final Map<UUID, BukkitTask> inviteExpiry = new ConcurrentHashMap<>();

    /** Players who have party chat always enabled */
    private final Set<UUID> alwaysChat = Collections.newSetFromMap(new ConcurrentHashMap<>());

    /** Invite expire seconds */
    private static final int INVITE_EXPIRE = 60;

    public PartyManager(AdvancedFriends plugin) {
        this.plugin = plugin;
    }

    // -----------------------------------------------
    // Party lifecycle
    // -----------------------------------------------

    /**
     * Creates a new party with the given player as leader.
     * Returns false if the player is already in a party.
     */
    public boolean createParty(Player leader) {
        if (isInParty(leader.getUniqueId())) return false;
        Party party = new Party(leader.getUniqueId());
        partyMap.put(leader.getUniqueId(), party);
        return true;
    }

    /**
     * Disbands a party. All members are removed and notified.
     */
    public void disbandParty(Party party) {
        // Notify all members
        broadcastParty(party, "&cThe party has been disbanded.");

        // Remove all members
        for (UUID uuid : new HashSet<>(party.getMembers())) {
            partyMap.remove(uuid);
            alwaysChat.remove(uuid);
        }

        // Cancel pending invites for this party
        for (UUID invitee : new HashSet<>(party.getPendingInvites())) {
            cancelInviteTask(invitee);
        }
    }

    /**
     * Removes a player from their party. If they were leader, assigns next member.
     * If party becomes empty, disbands it.
     */
    public void leaveParty(Player player) {
        Party party = partyMap.get(player.getUniqueId());
        if (party == null) return;

        party.removeMember(player.getUniqueId());
        partyMap.remove(player.getUniqueId());
        alwaysChat.remove(player.getUniqueId());

        if (party.getSize() == 0) return; // Was last member

        // If leader left, assign new leader
        if (party.isLeader(player.getUniqueId())) {
            UUID newLeader = party.getMembers().iterator().next();
            party.setLeader(newLeader);
            Player newLeaderPlayer = Bukkit.getPlayer(newLeader);
            if (newLeaderPlayer != null) {
                ChatUtil.sendPrefixed(newLeaderPlayer, "&eYou are now the party leader.");
            }
        }

        broadcastParty(party, "&e" + player.getName() + " &fleft the party.");
    }

    // -----------------------------------------------
    // Invites
    // -----------------------------------------------

    /**
     * Sends a party invite from leader to target.
     * Returns false if target already invited or in party.
     */
    public boolean sendInvite(Party party, Player inviter, Player target) {
        if (isInParty(target.getUniqueId())) return false;
        if (party.hasInvite(target.getUniqueId())) return false;

        party.addInvite(target.getUniqueId());

        // Expire task
        BukkitTask task = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (party.hasInvite(target.getUniqueId())) {
                party.removeInvite(target.getUniqueId());
                inviteExpiry.remove(target.getUniqueId());
                ChatUtil.sendPrefixed(inviter, "&7Invite to &e" + target.getName() + " &7expired.");
                ChatUtil.sendPrefixed(target, "&7Party invite from &e" + inviter.getName() + " &7expired.");
            }
        }, INVITE_EXPIRE * 20L);

        inviteExpiry.put(target.getUniqueId(), task);
        return true;
    }

    /**
     * Accepts a party invite for the given player.
     * Returns the party they joined, or null if no invite existed.
     */
    public Party acceptInvite(Player player, Party party) {
        if (!party.hasInvite(player.getUniqueId())) return null;

        cancelInviteTask(player.getUniqueId());
        party.removeInvite(player.getUniqueId());
        party.addMember(player.getUniqueId());
        partyMap.put(player.getUniqueId(), party);

        broadcastParty(party, "&e" + player.getName() + " &fjoined the party!");
        return party;
    }

    /**
     * Declines a party invite.
     */
    public void declineInvite(Player player, Party party) {
        cancelInviteTask(player.getUniqueId());
        party.removeInvite(player.getUniqueId());
    }

    /** Finds a party that has a pending invite for the given player. */
    public Party findInviteFor(UUID playerUUID) {
        for (Party party : new HashSet<>(partyMap.values())) {
            if (party.hasInvite(playerUUID)) return party;
        }
        return null;
    }

    private void cancelInviteTask(UUID uuid) {
        BukkitTask task = inviteExpiry.remove(uuid);
        if (task != null) task.cancel();
    }

    // -----------------------------------------------
    // Party chat
    // -----------------------------------------------

    /**
     * Sends a party chat message from the given player.
     */
    public void sendPartyChat(Party party, Player sender, String message) {
        String prefix    = ChatUtil.colorize(ChatUtil.getPartyPrefix());
        String body      = ChatUtil.colorize("&f" + sender.getName() + " &8\u00bb &f" + message);
        String formatted = prefix + "\u00A7r\u00A7f" + body;
        for (UUID uuid : party.getMembers()) {
            Player member = Bukkit.getPlayer(uuid);
            if (member != null) member.sendMessage(formatted);
        }
    }

    /**
     * Toggles always-on party chat for a player.
     * Returns true if now enabled, false if disabled.
     */
    public boolean toggleAlwaysChat(UUID playerUUID) {
        if (alwaysChat.contains(playerUUID)) {
            alwaysChat.remove(playerUUID);
            return false;
        } else {
            alwaysChat.add(playerUUID);
            return true;
        }
    }

    public void setAlwaysChat(UUID playerUUID, boolean value) {
        if (value) alwaysChat.add(playerUUID);
        else alwaysChat.remove(playerUUID);
    }

    public boolean isAlwaysChat(UUID playerUUID) {
        return alwaysChat.contains(playerUUID);
    }

    // -----------------------------------------------
    // Lookups
    // -----------------------------------------------

    public Party getParty(UUID playerUUID) {
        return partyMap.get(playerUUID);
    }

    public boolean isInParty(UUID playerUUID) {
        return partyMap.containsKey(playerUUID);
    }

    // -----------------------------------------------
    // Broadcast helpers
    // -----------------------------------------------

    /**
     * Broadcasts a prefixed message to all online party members.
     */
    public void broadcastParty(Party party, String message) {
        String prefix    = ChatUtil.colorize(ChatUtil.getPartyPrefix());
        String body      = ChatUtil.colorize("&f" + message);
        String formatted = prefix + "\u00A7r\u00A7f" + body;
        for (UUID uuid : party.getMembers()) {
            Player member = Bukkit.getPlayer(uuid);
            if (member != null) member.sendMessage(formatted);
        }
    }

    // -----------------------------------------------
    // Cleanup
    // -----------------------------------------------

    public void cancelAll() {
        inviteExpiry.values().forEach(BukkitTask::cancel);
        inviteExpiry.clear();
    }
}