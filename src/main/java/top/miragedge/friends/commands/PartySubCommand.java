package top.miragedge.friends.commands;

import top.miragedge.friends.MiragEdgeFriends;
import top.miragedge.friends.party.Party;
import top.miragedge.friends.party.PartyManager;
import top.miragedge.friends.utils.ChatUtil;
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

    private final MiragEdgeFriends plugin;
    private final PartyManager pm;

    public PartySubCommand(MiragEdgeFriends plugin) {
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
            ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-already-in", "&c你已经在队伍中了。使用 &e/friend party leave &c先退出当前队伍。"));
            return;
        }
        pm.createParty(player);
        ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-created", "&a队伍已创建！使用 &e/friend party invite <玩家> &a邀请其他玩家。"));
    }

    private void handleInvite(Player player, String[] args) {
        if (args.length < 3) {
            ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-invite-usage", "&c用法: /friend party invite <玩家>"));
            return;
        }

        // Auto-create party if player has none
        if (!pm.isInParty(player.getUniqueId())) {
            pm.createParty(player);
            ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-auto-created", "&a已自动创建队伍。"));
        }

        Party party = pm.getParty(player.getUniqueId());

        if (!party.isLeader(player.getUniqueId())) {
            ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-only-leader-invite", "&c只有队长才能邀请玩家。"));
            return;
        }

        Player target = Bukkit.getPlayer(args[2]);
        if (target == null) {
            ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-player-offline", "&c玩家 &e{player} &c当前不在线。").replace("{player}", args[2]));
            return;
        }
        if (target.equals(player)) {
            ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-cannot-invite-self", "&c你不能邀请自己。"));
            return;
        }
        if (pm.isInParty(target.getUniqueId())) {
            ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-target-already-in", "&e{player} &c已经在队伍中了。").replace("{player}", target.getName()));
            return;
        }
        if (party.isMember(target.getUniqueId())) {
            ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-already-member", "&e{player} &c已经在你的队伍中了。").replace("{player}", target.getName()));
            return;
        }

        // Check if target has party invites disabled
        if (!plugin.getSettingsManager().getSetting(target.getUniqueId(), "party")) {
            ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-disabled", "&c{player} 已关闭队伍邀请。").replace("{player}", target.getName()));
            return;
        }

        boolean sent = pm.sendInvite(party, player, target);
        if (!sent) {
            ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-invite-already-sent", "&c已经向 &e{player} &c发送过邀请了。").replace("{player}", target.getName()));
            return;
        }

        ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-invite-sent", "&a已向 &e{player} &a发送队伍邀请！").replace("{player}", target.getName()));

        // Notify target with clickable buttons
        sendInviteNotification(target, player.getName());
    }

    private void handleAccept(Player player) {
        Party party = pm.findInviteFor(player.getUniqueId());
        if (party == null) {
            ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-no-invite", "&c你没有任何待处理的队伍邀请。"));
            return;
        }
        if (pm.isInParty(player.getUniqueId())) {
            ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-must-leave-first", "&c你必须先退出当前队伍。"));
            return;
        }

        pm.acceptInvite(player, party);
        ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-joined", "&a你已加入队伍！"));
    }

    private void handleDecline(Player player) {
        Party party = pm.findInviteFor(player.getUniqueId());
        if (party == null) {
            ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-no-invite", "&c你没有任何待处理的队伍邀请。"));
            return;
        }

        pm.declineInvite(player, party);
        ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-declined", "&c已拒绝队伍邀请。"));

        // Notify leader
        Player leader = Bukkit.getPlayer(party.getLeader());
        if (leader != null) {
            ChatUtil.sendPartyPrefixed(leader, plugin.getConfig().getString("messages.party-leader-declined", "&e{player} &c拒绝了你的队伍邀请。").replace("{player}", player.getName()));
        }
    }

    private void handleKick(Player player, String[] args) {
        if (args.length < 3) {
            ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-kick-usage", "&c用法: /friend party kick <玩家>"));
            return;
        }

        Party party = pm.getParty(player.getUniqueId());
        if (party == null) {
            ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-not-in", "&c你不在队伍中。"));
            return;
        }
        if (!party.isLeader(player.getUniqueId())) {
            ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-only-leader-kick", "&c只有队长才能踢出成员。"));
            return;
        }

        Player target = Bukkit.getPlayer(args[2]);
        if (target == null || !party.isMember(target.getUniqueId())) {
            ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-not-member", "&c该玩家不在你的队伍中。"));
            return;
        }
        if (target.equals(player)) {
            ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-cannot-kick-self", "&c你不能踢出自己。使用 &e/friend party disband&c 解散队伍。"));
            return;
        }

        pm.leaveParty(target);
        ChatUtil.sendPartyPrefixed(target, plugin.getConfig().getString("messages.party-kicked", "&c你已被踢出队伍。"));
        pm.broadcastParty(party, plugin.getConfig().getString("messages.party-kicked-notify", "&e{player} &f被踢出了队伍。").replace("{player}", target.getName()));
    }

    private void handleLeave(Player player) {
        if (!pm.isInParty(player.getUniqueId())) {
            ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-not-in", "&c你不在队伍中。"));
            return;
        }

        Party party = pm.getParty(player.getUniqueId());
        boolean wasLeader = party.isLeader(player.getUniqueId());
        int size = party.getSize();

        pm.leaveParty(player);
        ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-left", "&a你已退出队伍。"));

        // If leader left and was last member, party is gone
        if (wasLeader && size == 1) {
            ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-disbanded", "&7你的队伍已解散。"));
        }
    }

    private void handleDisband(Player player) {
        Party party = pm.getParty(player.getUniqueId());
        if (party == null) {
            ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-not-in", "&c你不在队伍中。"));
            return;
        }
        if (!party.isLeader(player.getUniqueId())) {
            ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-only-leader-disband", "&c只有队长才能解散队伍。"));
            return;
        }

        pm.disbandParty(party);
    }

    private void handleList(Player player) {
        Party party = pm.getParty(player.getUniqueId());
        if (party == null) {
            ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-not-in", "&c你不在队伍中。"));
            return;
        }

        ChatUtil.send(player, ChatUtil.colorize(ChatUtil.getPartyPrefix() + " &f队伍成员 &8(" + party.getSize() + ")"));
        for (UUID uuid : party.getMembers()) {
            Player member = Bukkit.getPlayer(uuid);
            String name = plugin.getFriendManager().getPlayerName(uuid);
            boolean online = member != null;
            String leaderTag = party.isLeader(uuid) ? " &6[队长]" : "";
            String status = online ? "&a● " : "&7● ";
            ChatUtil.send(player, "  " + status + "&f" + name + leaderTag);
        }
    }

    private void handleChat(Player player, String[] args) {
        if (!pm.isInParty(player.getUniqueId())) {
            ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-not-in", "&c你不在队伍中。"));
            return;
        }

        Party party = pm.getParty(player.getUniqueId());

        // /friend party chat always
        if (args.length >= 3 && args[2].equalsIgnoreCase("always")) {
            pm.setAlwaysChat(player.getUniqueId(), true);
            ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-chat-always-on", "&a常驻队伍聊天已开启。直接输入文字即可在队伍中聊天。"));
            ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-chat-always-hint", "&7关闭请使用 &e/friend party chat disable&7。"));
            return;
        }

        // /friend party chat disable
        if (args.length >= 3 && args[2].equalsIgnoreCase("disable")) {
            pm.setAlwaysChat(player.getUniqueId(), false);
            ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-chat-always-off", "&c常驻队伍聊天已关闭。"));
            return;
        }

        // /friend party chat <message>
        if (args.length < 3) {
            ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-chat-usage", "&c用法: /friend party chat <消息>"));
            ChatUtil.sendPartyPrefixed(player, plugin.getConfig().getString("messages.party-chat-always-hint", "&7使用 &e/friend party chat always &7开启常驻聊天。"));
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
                resetStr + ChatUtil.colorize("&f " + inviterName + " &f邀请你加入他们的队伍！ ")
        );

        net.md_5.bungee.api.chat.TextComponent accept = new net.md_5.bungee.api.chat.TextComponent(
                ChatUtil.colorize("&a[接受]")
        );
        accept.setHoverEvent(new net.md_5.bungee.api.chat.HoverEvent(
                net.md_5.bungee.api.chat.HoverEvent.Action.SHOW_TEXT,
                new net.md_5.bungee.api.chat.ComponentBuilder(ChatUtil.colorize("&a点击接受")).create()
        ));
        accept.setClickEvent(new net.md_5.bungee.api.chat.ClickEvent(
                net.md_5.bungee.api.chat.ClickEvent.Action.RUN_COMMAND, "/friend party accept"));

        net.md_5.bungee.api.chat.TextComponent space = new net.md_5.bungee.api.chat.TextComponent(
                ChatUtil.colorize(" &7| ")
        );

        net.md_5.bungee.api.chat.TextComponent decline = new net.md_5.bungee.api.chat.TextComponent(
                ChatUtil.colorize("&c[拒绝]")
        );
        decline.setHoverEvent(new net.md_5.bungee.api.chat.HoverEvent(
                net.md_5.bungee.api.chat.HoverEvent.Action.SHOW_TEXT,
                new net.md_5.bungee.api.chat.ComponentBuilder(ChatUtil.colorize("&c点击拒绝")).create()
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
        ChatUtil.send(player, ChatUtil.colorize("  " + ChatUtil.getPrefix() + " &8— &7队伍命令"));
        ChatUtil.send(player, ChatUtil.colorize("&#FF8C00&m                                        "));
        ChatUtil.send(player, "  &#FF8C00/friend party create          &f» &7创建队伍");
        ChatUtil.send(player, "  &#FF8C00/friend party invite &8<&7玩家&8>  &f» &7邀请玩家");
        ChatUtil.send(player, "  &#FF8C00/friend party accept          &f» &7接受邀请");
        ChatUtil.send(player, "  &#FF8C00/friend party decline         &f» &7拒绝邀请");
        ChatUtil.send(player, "  &#FF8C00/friend party kick &8<&7玩家&8>    &f» &7踢出成员");
        ChatUtil.send(player, "  &#FF8C00/friend party leave           &f» &7退出队伍");
        ChatUtil.send(player, "  &#FF8C00/friend party disband         &f» &7解散队伍");
        ChatUtil.send(player, "  &#FF8C00/friend party list            &f» &7查看成员");
        ChatUtil.send(player, "");
        ChatUtil.send(player, "  &#FFD700/friend party chat &8<&7消息&8>       &f» &7发送队伍消息");
        ChatUtil.send(player, "  &#FFD700/friend party chat always     &f» &7开启常驻聊天");
        ChatUtil.send(player, "  &#FFD700/friend party chat disable    &f» &7关闭常驻聊天");
        ChatUtil.send(player, ChatUtil.colorize("<gradient:#FF8C00:#FFD700>&m                                        </gradient>"));
    }
}