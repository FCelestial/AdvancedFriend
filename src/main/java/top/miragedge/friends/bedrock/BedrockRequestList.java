package top.miragedge.friends.bedrock;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.geysermc.cumulus.form.ModalForm;
import org.geysermc.cumulus.form.SimpleForm;
import top.miragedge.friends.MiragEdgeFriends;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * BE 请求列表表单（SimpleForm）。
 *
 * 展示所有待处理的好友请求。
 * 点击请求 → ModalForm 确认接受/拒绝。
 * 无请求时显示提示信息，提供返回按钮。
 */
public final class BedrockRequestList {

    private static final String FORM_ID = "requestlist";

    private BedrockRequestList() {
    }

    /**
     * 打开请求列表表单。
     */
    public static void open(Player player, MiragEdgeFriends plugin) {
        if (player == null || !player.isOnline()) {
            return;
        }
        UUID pid = player.getUniqueId();
        if (!BedrockFormNav.isBedrockPlayer(pid)) {
            return;
        }
        BedrockFormNav.push(pid, FORM_ID);

        // 获取待处理请求（同步内存操作，线程安全）
        Set<UUID> pending = plugin.getRequestManager().getPendingRequestsFor(pid);

        if (pending.isEmpty()) {
            // 无请求时显示提示
            SimpleForm emptyForm = SimpleForm.builder()
                    .title("请求列表")
                    .content("§7目前没有待处理的好友请求")
                    .button("§7返回主菜单")
                    .validResultHandler((f, response) -> {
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

        // 构建请求列表
        List<UUID> requesters = new ArrayList<>(pending);
        // 按发送者名字排序
        requesters.sort((a, b) -> {
            String na = plugin.getFriendManager().getPlayerName(a);
            String nb = plugin.getFriendManager().getPlayerName(b);
            return na.compareToIgnoreCase(nb);
        });

        var builder = SimpleForm.builder()
                .title("§6请求列表")
                .content("§7共 §f" + requesters.size() + " §7条待处理请求\n\n§e点击请求后选择接受或拒绝");

        for (UUID uid : requesters) {
            String name = plugin.getFriendManager().getPlayerName(uid);
            builder.button("§e" + name);
        }

        builder.button("§7返回主菜单");

        final List<UUID> requesterList = requesters;
        builder.validResultHandler((form, response) -> {
            int idx = response.getClickedButtonId();
            if (idx < 0) {
                return;
            }
            Bukkit.getScheduler().runTask(plugin, () -> {
                Player p = Bukkit.getPlayer(pid);
                if (p == null || !p.isOnline()) {
                    return;
                }
                if (idx == requesterList.size()) {
                    BedrockMainMenu.open(p, plugin);
                    return;
                }
                if (idx < requesterList.size()) {
                    UUID senderUUID = requesterList.get(idx);
                    String senderName = plugin.getFriendManager().getPlayerName(senderUUID);
                    openRequestAction(p, plugin, senderUUID, senderName);
                }
            });
        });

        BedrockFormNav.openForm(player, builder.closedResultHandler(() -> {}).build());
    }

    /**
     * 打开请求操作确认（ModalForm）。
     * 接受或拒绝好友请求。
     */
    private static void openRequestAction(Player player, MiragEdgeFriends plugin,
                                           UUID senderUUID, String senderName) {
        UUID pid = player.getUniqueId();

        ModalForm form = ModalForm.builder()
                .title("好友请求")
                .content("§e" + senderName + " §7向你发送了好友请求\n\n操作：")
                .button1("§a接受")
                .button2("§c拒绝")
                .validResultHandler((f, response) -> {
                    Boolean result = response.getResult();
                    if (result == null) {
                        return;
                    }
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        Player p = Bukkit.getPlayer(pid);
                        if (p == null || !p.isOnline()) {
                            return;
                        }
                        if (result) {
                            // 接受
                            p.performCommand("friend accept " + senderName);
                        } else {
                            // 拒绝
                            p.performCommand("friend deny " + senderName);
                        }
                    });
                })
                .closedResultHandler(() -> {})
                .build();

        BedrockFormNav.openForm(player, form);
    }
}