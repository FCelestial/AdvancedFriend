package top.miragedge.friends.commands;

import top.miragedge.friends.MiragEdgeFriends;
import top.miragedge.friends.utils.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * 处理 /friend birthday 子命令。
 * 子命令: set <MM-DD>, remove, view [player]
 */
public class BirthdayCommand {

    private final MiragEdgeFriends plugin;

    private static final DateTimeFormatter MONTH_DAY_FORMATTER = DateTimeFormatter.ofPattern("MM-dd");

    public BirthdayCommand(MiragEdgeFriends plugin) {
        this.plugin = plugin;
    }

    public void handle(Player player, String[] args) {
        if (!player.hasPermission("miragedgefriends.birthday")) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.no-permission",
                    "&c你没有权限使用此命令。"));
            return;
        }

        if (args.length < 2) {
            sendBirthdayHelp(player);
            return;
        }

        switch (args[1].toLowerCase()) {
            case "set"    -> handleSet(player, args);
            case "remove" -> handleRemove(player);
            case "view"   -> handleView(player, args);
            default       -> sendBirthdayHelp(player);
        }
    }

    /**
     * /friend birthday set <MM-DD> — 设置自己的生日
     */
    private void handleSet(Player player, String[] args) {
        if (args.length < 3) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.birthday-set-usage",
                    "&c用法: /friend birthday set <MM-DD> (例如 05-20)"));
            return;
        }

        String dateStr = args[2];

        // 验证日期格式 MM-DD
        if (!dateStr.matches("\\d{2}-\\d{2}")) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.birthday-invalid-format",
                    "&c日期格式错误，请使用 MM-DD 格式，例如 05-20"));
            return;
        }

        // 验证日期是否合法（如 02-30 应被拒绝）
        try {
            LocalDate.parse("2000-" + dateStr, DateTimeFormatter.ofPattern("yyyy-MM-dd"));
        } catch (DateTimeParseException e) {
            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.birthday-invalid-date",
                    "&c日期不合法，请检查月份和日期是否正确。"));
            return;
        }

        plugin.getBirthdayManager().setBirthday(player.getUniqueId(), dateStr)
                .thenRun(() -> Bukkit.getScheduler().runTask(plugin, () ->
                        ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.birthday-set",
                                "&a生日已设置为 &e%date%&a！").replace("%date%", dateStr))
                ));
    }

    /**
     * /friend birthday remove — 删除自己的生日
     */
    private void handleRemove(Player player) {
        plugin.getBirthdayManager().getBirthday(player.getUniqueId()).thenAccept(birthday -> {
            if (birthday == null) {
                Bukkit.getScheduler().runTask(plugin, () ->
                        ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.birthday-not-set",
                                "&c你还没有设置生日。"))
                );
                return;
            }

            plugin.getBirthdayManager().removeBirthday(player.getUniqueId())
                    .thenRun(() -> Bukkit.getScheduler().runTask(plugin, () ->
                            ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.birthday-removed",
                                    "&c已删除你的生日信息。"))
                    ));
        });
    }

    /**
     * /friend birthday view [player] — 查看生日（默认查看自己）
     */
    private void handleView(Player player, String[] args) {
        UUID targetUUID;
        String targetName;

        if (args.length >= 3) {
            Player targetPlayer = Bukkit.getPlayer(args[2]);
            if (targetPlayer != null) {
                targetUUID = targetPlayer.getUniqueId();
                targetName = targetPlayer.getName();
            } else {
                @SuppressWarnings("deprecation")
                OfflinePlayer offline = Bukkit.getOfflinePlayer(args[2]);
                if (offline.hasPlayedBefore()) {
                    targetUUID = offline.getUniqueId();
                    targetName = offline.getName() != null ? offline.getName() : args[2];
                } else {
                    ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.player-not-found",
                            "&c玩家 &e%player% &c未找到。").replace("%player%", args[2]));
                    return;
                }
            }
        } else {
            targetUUID = player.getUniqueId();
            targetName = player.getName();
        }

        plugin.getBirthdayManager().getBirthday(targetUUID).thenAccept(birthday -> {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (birthday == null) {
                    if (targetUUID.equals(player.getUniqueId())) {
                        ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.birthday-not-set",
                                "&c你还没有设置生日。使用 &e/friend birthday set <MM-DD> &c来设置。"));
                    } else {
                        ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.birthday-player-not-set",
                                "&e%player% &c还没有设置生日。").replace("%player%", targetName));
                    }
                    return;
                }

                // 检查今天是否是生日
                String today = LocalDate.now().format(MONTH_DAY_FORMATTER);
                boolean isToday = birthday.equals(today) || (birthday.length() > 5 && birthday.endsWith(today));

                if (targetUUID.equals(player.getUniqueId())) {
                    ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.birthday-view-self",
                            "&a你的生日是 &e%date%&a%today%").replace("%date%", birthday)
                            .replace("%today%", isToday ? " &6(今天！)" : ""));
                } else {
                    ChatUtil.sendPrefixed(player, plugin.getConfig().getString("messages.birthday-view-other",
                            "&e%player% &a的生日是 &e%date%&a%today%")
                            .replace("%player%", targetName)
                            .replace("%date%", birthday)
                            .replace("%today%", isToday ? " &6(今天！)" : ""));
                }
            });
        });
    }

    private void sendBirthdayHelp(Player player) {
        ChatUtil.send(player, "  &#FF8C00/friend birthday set &8<&7MM-DD&8>  &f» &7设置你的生日");
        ChatUtil.send(player, "  &#FF8C00/friend birthday remove      &f» &7删除你的生日");
        ChatUtil.send(player, "  &#FF8C00/friend birthday view &8[&7player&8] &f» &7查看生日");
    }

    /**
     * 获取子命令补全列表
     */
    public List<String> getTabCompletions(String[] args) {
        if (args.length == 2) {
            return Arrays.asList("set", "remove", "view");
        }
        if (args.length == 3) {
            String sub = args[1].toLowerCase();
            if (sub.equals("set")) {
                // 提示日期格式 MM-DD
                return Arrays.asList("MM-DD");
            }
            if (sub.equals("view")) {
                return Bukkit.getOnlinePlayers().stream()
                        .map(Player::getName)
                        .filter(n -> n.toLowerCase().startsWith(args[2].toLowerCase()))
                        .collect(java.util.stream.Collectors.toList());
            }
        }
        return java.util.Collections.emptyList();
    }
}