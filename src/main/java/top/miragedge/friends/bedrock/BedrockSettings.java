package top.miragedge.friends.bedrock;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.geysermc.cumulus.form.CustomForm;
import top.miragedge.friends.MiragEdgeFriends;

import java.util.UUID;
import java.util.logging.Level;

/**
 * BE 设置表单（CustomForm）。
 *
 * 4 个 toggle 开关：
 *   好友请求 | 上线通知 | 位置共享 | 队伍邀请
 * 提交后逐个写入 SettingsManager。
 */
public final class BedrockSettings {

    private static final String FORM_ID = "settings";

    private BedrockSettings() {
    }

    /**
     * 打开设置表单。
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

        var sm = plugin.getSettingsManager();

        // 同步读取当前值（缓存，线程安全）
        boolean req = sm.getSetting(pid, sm.KEY_REQUESTS);
        boolean join = sm.getSetting(pid, sm.KEY_JOIN_MESSAGES);
        boolean location = sm.getSetting(pid, "location");
        boolean party = sm.getSetting(pid, sm.KEY_PARTY);

        CustomForm form = CustomForm.builder()
                .title("§6好友设置")
                .label("§7配置你的好友功能偏好\n\n§e★ 通讯设置\n§7控制好友请求和通知")
                .toggle("§a接收好友请求", req)
                .toggle("上线通知", join)
                .toggle("位置共享", location)
                .toggle("队伍邀请", party)
                .validResultHandler((f, response) -> {
                    // 读取 toggle 值
                    boolean newReq = response.getToggle(1);
                    boolean newJoin = response.getToggle(2);
                    boolean newLocation = response.getToggle(3);
                    boolean newParty = response.getToggle(4);

                    Bukkit.getScheduler().runTask(plugin, () -> {
                        // 逐个写入（同步更新缓存 + 异步持久化）
                        sm.setSetting(pid, sm.KEY_REQUESTS, newReq)
                                .exceptionally(ex -> {
                                    plugin.getLogger().log(Level.SEVERE, "Failed to save setting " + sm.KEY_REQUESTS + " for " + pid, ex);
                                    return null;
                                });
                        sm.setSetting(pid, sm.KEY_JOIN_MESSAGES, newJoin)
                                .exceptionally(ex -> {
                                    plugin.getLogger().log(Level.SEVERE, "Failed to save setting " + sm.KEY_JOIN_MESSAGES + " for " + pid, ex);
                                    return null;
                                });
                        sm.setSetting(pid, "location", newLocation)
                                .exceptionally(ex -> {
                                    plugin.getLogger().log(Level.SEVERE, "Failed to save setting location for " + pid, ex);
                                    return null;
                                });
                        sm.setSetting(pid, sm.KEY_PARTY, newParty)
                                .exceptionally(ex -> {
                                    plugin.getLogger().log(Level.SEVERE, "Failed to save setting " + sm.KEY_PARTY + " for " + pid, ex);
                                    return null;
                                });
                    });
                })
                .closedResultHandler(() -> {})
                .build();

        BedrockFormNav.openForm(player, form);
    }
}