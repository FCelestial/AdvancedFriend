package top.miragedge.friends.bedrock;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.geysermc.cumulus.form.CustomForm;
import org.geysermc.cumulus.form.SimpleForm;
import top.miragedge.friends.MiragEdgeFriends;
import top.miragedge.friends.model.OfflineMessage;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.UUID;

/**
 * BE 离线留言表单（SimpleForm 列表 + CustomForm 详情）。
 *
 * 入口：{@link #open(Player, MiragEdgeFriends)}
 */
public final class BedrockOfflineMessages {

    private static final String FORM_ID = "offline_messages";

    private BedrockOfflineMessages() {}

    /**
     * 打开离线留言列表。
     *
     * @param player 基岩版玩家
     * @param plugin 插件实例
     */
    public static void open(Player player, MiragEdgeFriends plugin) {
        if (player == null || !player.isOnline()) return;
        UUID pid = player.getUniqueId();
        if (!BedrockFormNav.isBedrockPlayer(pid)) return;

        plugin.getOfflineMessageManager().getMessages(pid).thenAccept(messages -> {
            if (!player.isOnline()) return;
            if (messages == null || messages.isEmpty()) {
                SimpleForm emptyForm = SimpleForm.builder()
                        .title("离线留言")
                        .content("§7你暂时没有离线留言。")
                        .button("§7返回主菜单")
                        .validResultHandler((f, r) -> {
                            Bukkit.getScheduler().runTask(plugin, () -> {
                                Player p = Bukkit.getPlayer(pid);
                                if (p != null && p.isOnline()) {
                                    BedrockMainMenu.open(p, plugin);
                                }
                            });
                        })
                        .closedResultHandler(() -> {})
                        .build();
                BedrockFormNav.openForm(player, emptyForm);
                return;
            }

            BedrockFormNav.push(pid, FORM_ID);

            // 排序：未读在前，然后按时间降序
            messages.sort((a, b) -> {
                if (a.isRead() != b.isRead()) return a.isRead() ? 1 : -1;
                return Long.compare(b.getSentAt(), a.getSentAt());
            });

            SimpleForm.Builder builder = SimpleForm.builder()
                    .title("§6离线留言 (" + messages.size() + "条)")
                    .content("§7共 §f" + messages.size() + " §7条留言\n\n§e未读留言显示为绿色\n§7点击查看详情");

            for (OfflineMessage msg : messages) {
                String senderName = plugin.getFriendManager().getPlayerName(msg.getFromUuid());
                String prefix = msg.isRead() ? "§7" : "§a[未读] ";
                String preview = msg.getMessage();
                if (preview != null && preview.length() > 20) {
                    preview = preview.substring(0, 20) + "...";
                }
                builder.button(prefix + senderName + "§7: " + (preview != null ? preview : ""));
            }

            builder.button("§7返回主菜单");

            final List<OfflineMessage> msgList = messages;
            builder.validResultHandler((form, response) -> {
                int idx = response.getClickedButtonId();
                if (idx < 0) return;
                if (idx >= msgList.size()) {
                    // 返回主菜单
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        Player p = Bukkit.getPlayer(pid);
                        if (p != null && p.isOnline()) {
                            BedrockMainMenu.open(p, plugin);
                        }
                    });
                    return;
                }
                OfflineMessage clicked = msgList.get(idx);
                openDetail(player, plugin, clicked, pid);
            });

            BedrockFormNav.openForm(player, builder.closedResultHandler(() -> {}).build());
        });
    }

    /**
     * 打开留言详情（CustomForm）。
     */
    private static void openDetail(Player player, MiragEdgeFriends plugin,
                                    OfflineMessage msg, UUID pid) {
        String senderName = plugin.getFriendManager().getPlayerName(msg.getFromUuid());
        String time = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date(msg.getSentAt()));

        StringBuilder content = new StringBuilder();
        content.append("§f来自: §e").append(senderName).append("\n\n");
        content.append("§f时间: §7").append(time).append("\n\n");
        content.append("§f内容:\n§f").append(msg.getMessage()).append("\n\n");
        if (msg.isRead()) {
            content.append("§7[已读]");
        } else {
            content.append("§a[未读]");
        }

        CustomForm.Builder builder = CustomForm.builder()
                .title("留言详情")
                .label(content.toString())
                .toggle("§a标记为已读", !msg.isRead())
                .validResultHandler((form, response) -> {
                    boolean markAsRead = response.getToggle(1);
                    if (markAsRead && !msg.isRead()) {
                        plugin.getOfflineMessageManager().markRead(msg.getId());
                    }
                    // 返回列表
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        Player p = Bukkit.getPlayer(pid);
                        if (p != null && p.isOnline()) {
                            open(p, plugin);
                        }
                    });
                })
                .closedResultHandler(() -> {
                    // 关闭时返回列表（调度到主线程）
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        Player p = Bukkit.getPlayer(pid);
                        if (p != null && p.isOnline()) {
                            open(p, plugin);
                        }
                    });
                });

        BedrockFormNav.openForm(player, builder.build());
    }
}