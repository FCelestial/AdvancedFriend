package me.execute.advancedfriends.commands;

import me.execute.advancedfriends.AdvancedFriends;
import me.execute.advancedfriends.party.Party;
import me.execute.advancedfriends.party.PartyManager;
import me.execute.advancedfriends.utils.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.UUID;

/**
 * Handles all /friend party <sub> commands.
 * Called from FriendCommand when args[0] == "party".
 *
 * Sub-commands:
 *   create              — create a new party
 *   invite <player>     — invite a player
 *   accept              — accept a party invite
 *   decline             — decline a party invite
 *   kick <player>       — kick a member (leader only)
 *   leave               — leave current party
 *   disband             — disband party (leader only)
 *   list                — list party members
 *   chat <msg>          — send a party chat message
 *   chat always         — enable always-on party chat
 *   chat disable        — disable always-on party chat
 */
public class PartySubCommand {

    private final AdvancedFriends plugin;
    private final PartyManager pm;

    public PartySubCommand(AdvancedFriends plugin) {
        this.plugin = plugin;
        this.pm = plugin.getPartyManager();
    }

    public void handle(Player player, String[] args) {
        // args[0] == "party", args[1] == sub-command
        if (args.length < 2) {
            sendPartyHelp(player);
            return;
        }

        switch (args[1].toLowerCase()) {
            case "create"  -> handleCreate(player);
            case "invite"  -> handleInvite(player, args);
            case "accept"  -> handleAccept(player);
            case "decline", "deny" -> handleDecline(player);
            case "kick"    -> handleKick(player, args);
            case "leave"   -> handleLeave(player);
            case "disband" -> handleDisband(player);
            case "list"    -> handleList(player);
            case "chat"    -> handleChat(player, args);
            default        -> sendPartyHelp(player);
        }
    }

    // -----------------------------------------------
    // Handlers
    // -----------------------------------------------

    private void handleCreate(Player player) {
        if (pm.isInParty(player.getUniqueId())) {
            ChatUtil.sendPartyPrefixed(player, "&cYou are already in a party. Use &e/friend party leave &cfirst.");
            return;
        }
        pm.createParty(player);
        ChatUtil.sendPartyPrefixed(player, "&aParty created! Invite players with &e/friend party invite <player>&a.");
    }

    private void handleInvite(Player player, String[] args) {
        if (args.length < 3) {
            ChatUtil.sendPartyPrefixed(player, "&cUsage: /friend party invite <player>");
            return;
        }

        // Auto-create party if player has none
        if (!pm.isInParty(player.getUniqueId())) {
            pm.createParty(player);
            ChatUtil.sendPartyPrefixed(player, "&aParty created automatically.");
        }

        Party party = pm.getParty(player.getUniqueId());

        if (!party.isLeader(player.getUniqueId())) {
            ChatUtil.sendPartyPrefixed(player, "&cOnly the party leader can invite players.");
            return;
        }

        Player target = Bukkit.getPlayer(args[2]);
        if (target == null) {
            ChatUtil.sendPartyPrefixed(player, "&cPlayer &e" + args[2] + " &cis not online.");
            return;
        }
        if (target.equals(player)) {
            ChatUtil.sendPartyPrefixed(player, "&cYou cannot invite yourself.");
            return;
        }
        if (pm.isInParty(target.getUniqueId())) {
            ChatUtil.sendPartyPrefixed(player, "&e" + target.getName() + " &cis already in a party.");
            return;
        }
        if (party.isMember(target.getUniqueId())) {
            ChatUtil.sendPartyPrefixed(player, "&e" + target.getName() + " &cis already in your party.");
            return;
        }

        boolean sent = pm.sendInvite(party, player, target);
        if (!sent) {
            ChatUtil.sendPartyPrefixed(player, "&cAlready sent an invite to &e" + target.getName() + "&c.");
            return;
        }

        ChatUtil.sendPartyPrefixed(player, "&aParty invite sent to &e" + target.getName() + "&a.");

        // Notify target with clickable buttons
        sendInviteNotification(target, player.getName());
    }

    private void handleAccept(Player player) {
        Party party = pm.findInviteFor(player.getUniqueId());
        if (party == null) {
            ChatUtil.sendPartyPrefixed(player, "&cYou have no pending party invite.");
            return;
        }
        if (pm.isInParty(player.getUniqueId())) {
            ChatUtil.sendPartyPrefixed(player, "&cYou must leave your current party first.");
            return;
        }

        pm.acceptInvite(player, party);
        ChatUtil.sendPartyPrefixed(player, "&aYou joined the party!");
    }

    private void handleDecline(Player player) {
        Party party = pm.findInviteFor(player.getUniqueId());
        if (party == null) {
            ChatUtil.sendPartyPrefixed(player, "&cYou have no pending party invite.");
            return;
        }

        pm.declineInvite(player, party);
        ChatUtil.sendPartyPrefixed(player, "&cParty invite declined.");

        // Notify leader
        Player leader = Bukkit.getPlayer(party.getLeader());
        if (leader != null) {
            ChatUtil.sendPartyPrefixed(leader, "&e" + player.getName() + " &cdeclined your party invite.");
        }
    }

    private void handleKick(Player player, String[] args) {
        if (args.length < 3) {
            ChatUtil.sendPartyPrefixed(player, "&cUsage: /friend party kick <player>");
            return;
        }

        Party party = pm.getParty(player.getUniqueId());
        if (party == null) {
            ChatUtil.sendPartyPrefixed(player, "&cYou are not in a party.");
            return;
        }
        if (!party.isLeader(player.getUniqueId())) {
            ChatUtil.sendPartyPrefixed(player, "&cOnly the party leader can kick members.");
            return;
        }

        Player target = Bukkit.getPlayer(args[2]);
        if (target == null || !party.isMember(target.getUniqueId())) {
            ChatUtil.sendPartyPrefixed(player, "&cThat player is not in your party.");
            return;
        }
        if (target.equals(player)) {
            ChatUtil.sendPartyPrefixed(player, "&cYou cannot kick yourself. Use &e/friend party disband&c.");
            return;
        }

        pm.leaveParty(target);
        ChatUtil.sendPartyPrefixed(target, "&cYou have been kicked from the party.");
        pm.broadcastParty(party, "&e" + target.getName() + " &fwas kicked from the party.");
    }

    private void handleLeave(Player player) {
        if (!pm.isInParty(player.getUniqueId())) {
            ChatUtil.sendPartyPrefixed(player, "&cYou are not in a party.");
            return;
        }

        Party party = pm.getParty(player.getUniqueId());
        boolean wasLeader = party.isLeader(player.getUniqueId());
        int size = party.getSize();

        pm.leaveParty(player);
        ChatUtil.sendPartyPrefixed(player, "&aYou left the party.");

        // If leader left and was last member, party is gone
        if (wasLeader && size == 1) {
            ChatUtil.sendPartyPrefixed(player, "&7Your party was disbanded.");
        }
    }

    private void handleDisband(Player player) {
        Party party = pm.getParty(player.getUniqueId());
        if (party == null) {
            ChatUtil.sendPartyPrefixed(player, "&cYou are not in a party.");
            return;
        }
        if (!party.isLeader(player.getUniqueId())) {
            ChatUtil.sendPartyPrefixed(player, "&cOnly the party leader can disband the party.");
            return;
        }

        pm.disbandParty(party);
    }

    private void handleList(Player player) {
        Party party = pm.getParty(player.getUniqueId());
        if (party == null) {
            ChatUtil.sendPartyPrefixed(player, "&cYou are not in a party.");
            return;
        }

        ChatUtil.send(player, ChatUtil.colorize(ChatUtil.getPartyPrefix() + " &fParty Members &8(" + party.getSize() + ")"));
        for (UUID uuid : party.getMembers()) {
            Player member = Bukkit.getPlayer(uuid);
            String name = plugin.getFriendManager().getPlayerName(uuid);
            boolean online = member != null;
            String leaderTag = party.isLeader(uuid) ? " &6[Leader]" : "";
            String status = online ? "&a● " : "&7● ";
            ChatUtil.send(player, "  " + status + "&f" + name + leaderTag);
        }
    }

    private void handleChat(Player player, String[] args) {
        if (!pm.isInParty(player.getUniqueId())) {
            ChatUtil.sendPartyPrefixed(player, "&cYou are not in a party.");
            return;
        }

        Party party = pm.getParty(player.getUniqueId());

        // /friend party chat always
        if (args.length >= 3 && args[2].equalsIgnoreCase("always")) {
            pm.setAlwaysChat(player.getUniqueId(), true);
            ChatUtil.sendPartyPrefixed(player, "&aParty chat &aalways-on &aenabled. Type normally to chat in party.");
            ChatUtil.sendPartyPrefixed(player, "&7Disable with &e/friend party chat disable&7.");
            return;
        }

        // /friend party chat disable
        if (args.length >= 3 && args[2].equalsIgnoreCase("disable")) {
            pm.setAlwaysChat(player.getUniqueId(), false);
            ChatUtil.sendPartyPrefixed(player, "&cParty chat always-on &cdisabled.");
            return;
        }

        // /friend party chat <message>
        if (args.length < 3) {
            ChatUtil.sendPartyPrefixed(player, "&cUsage: /friend party chat <message>");
            ChatUtil.sendPartyPrefixed(player, "&7Or use &e/friend party chat always &7to keep it open.");
            return;
        }

        String message = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
        pm.sendPartyChat(party, player, message);
    }

    // -----------------------------------------------
    // Clickable invite notification
    // -----------------------------------------------

    private void sendInviteNotification(Player target, String inviterName) {
        // Build prefix and message as separate components to prevent gradient colour bleed
        String prefixStr = ChatUtil.colorize(ChatUtil.getPartyPrefix());
        String resetStr  = "§r§f";

        net.md_5.bungee.api.chat.TextComponent prefixComp = new net.md_5.bungee.api.chat.TextComponent(prefixStr);

        net.md_5.bungee.api.chat.TextComponent main = new net.md_5.bungee.api.chat.TextComponent(
                resetStr + ChatUtil.colorize("&f " + inviterName + " &finvited you to their party! ")
        );

        net.md_5.bungee.api.chat.TextComponent accept = new net.md_5.bungee.api.chat.TextComponent(
                ChatUtil.colorize("&a[ACCEPT]")
        );
        accept.setHoverEvent(new net.md_5.bungee.api.chat.HoverEvent(
                net.md_5.bungee.api.chat.HoverEvent.Action.SHOW_TEXT,
                new net.md_5.bungee.api.chat.ComponentBuilder(ChatUtil.colorize("&aClick to accept")).create()
        ));
        accept.setClickEvent(new net.md_5.bungee.api.chat.ClickEvent(
                net.md_5.bungee.api.chat.ClickEvent.Action.RUN_COMMAND, "/friend party accept"));

        net.md_5.bungee.api.chat.TextComponent space = new net.md_5.bungee.api.chat.TextComponent(
                ChatUtil.colorize(" &7| ")
        );

        net.md_5.bungee.api.chat.TextComponent decline = new net.md_5.bungee.api.chat.TextComponent(
                ChatUtil.colorize("&c[DECLINE]")
        );
        decline.setHoverEvent(new net.md_5.bungee.api.chat.HoverEvent(
                net.md_5.bungee.api.chat.HoverEvent.Action.SHOW_TEXT,
                new net.md_5.bungee.api.chat.ComponentBuilder(ChatUtil.colorize("&cClick to decline")).create()
        ));
        decline.setClickEvent(new net.md_5.bungee.api.chat.ClickEvent(
                net.md_5.bungee.api.chat.ClickEvent.Action.RUN_COMMAND, "/friend party decline"));

        prefixComp.addExtra(main);
        prefixComp.addExtra(accept);
        prefixComp.addExtra(space);
        prefixComp.addExtra(decline);
        target.spigot().sendMessage(prefixComp);
    }

    // -----------------------------------------------
    // Help
    // -----------------------------------------------

    private void sendPartyHelp(Player player) {
        ChatUtil.send(player, ChatUtil.colorize("&#FF8C00&m                                        "));
        ChatUtil.send(player, ChatUtil.colorize("  " + ChatUtil.getPrefix() + " &8— &7Party Commands"));
        ChatUtil.send(player, ChatUtil.colorize("&#FF8C00&m                                        "));
        ChatUtil.send(player, "  &#FF8C00/friend party create          &f» &7Create a party");
        ChatUtil.send(player, "  &#FF8C00/friend party invite &8<&7player&8>  &f» &7Invite a player");
        ChatUtil.send(player, "  &#FF8C00/friend party accept          &f» &7Accept an invite");
        ChatUtil.send(player, "  &#FF8C00/friend party decline         &f» &7Decline an invite");
        ChatUtil.send(player, "  &#FF8C00/friend party kick &8<&7player&8>    &f» &7Kick a member");
        ChatUtil.send(player, "  &#FF8C00/friend party leave           &f» &7Leave your party");
        ChatUtil.send(player, "  &#FF8C00/friend party disband         &f» &7Disband the party");
        ChatUtil.send(player, "  &#FF8C00/friend party list            &f» &7List party members");
        ChatUtil.send(player, "");
        ChatUtil.send(player, "  &#FFD700/friend party chat &8<&7msg&8>       &f» &7Send a party message");
        ChatUtil.send(player, "  &#FFD700/friend party chat always     &f» &7Keep party chat open");
        ChatUtil.send(player, "  &#FFD700/friend party chat disable    &f» &7Close always-on chat");
        ChatUtil.send(player, ChatUtil.colorize("<gradient:#FF8C00:#FFD700>&m                                        </gradient>"));
    }
}