package top.miragedge.friends.bedrock;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.geysermc.cumulus.form.SimpleForm;
import top.miragedge.friends.MiragEdgeFriends;

import java.util.UUID;

/**
 * BE 主菜单表单（SimpleForm）。
 *
 * 入口：{@link #open(Player, MiragEdgeFriends)}
 * 静态调用入口供 MiragEdgeFriends.openMain() 使用。
 */
public final class BedrockMainMenu {

    private static final String FORM_ID = "main";

    private BedrockMainMenu() {
    }

    /**
     * 打开 BE 主菜单。
     * 非基岩版玩家静默不发送。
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

        SimpleForm form = SimpleForm.builder()
                .title("§6锐界好友系统")
                .content("§7请选择一个操作:\n\n§e★ 好友管理\n§7好友列表 / 添加好友 / 请求列表\n\n§b★ 个性化\n§7设置 / 生日 / 分组\n\n§c★ 安全\n§7黑名单管理")
                .button("§e★ 好友列表")
                .button("§a☆ 添加好友")
                .button("§e☆ 请求列表")
                .button("§b⚙ 设置")
                .button("§d★ 生日")
                .button("§d☆ 分组")
                .button("§c☢ 黑名单")
                .button("§7← 返回主菜单")
                .validResultHandler((f, response) -> {
                    int idx = response.getClickedButtonId();
                    if (idx < 0) {
                        return;
                    }
                    // 调度到主线程执行
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        Player p = Bukkit.getPlayer(pid);
                        if (p == null || !p.isOnline()) {
                            return;
                        }
                        switch (idx) {
                            case 0 -> BedrockFriendList.open(p, plugin);
                            case 1 -> BedrockAddFriend.open(p, plugin);
                            case 2 -> BedrockRequestList.open(p, plugin);
                            case 3 -> BedrockSettings.open(p, plugin);
                            case 4 -> BedrockBirthday.open(p, plugin);
                            case 5 -> BedrockGroupManage.open(p, plugin);
                            case 6 -> BedrockBlacklist.open(p, plugin);
                            case 7 -> p.performCommand("menu");
                            default -> {
                            }
                        }
                    });
                })
                .closedResultHandler(() -> {})
                .build();

        BedrockFormNav.openForm(player, form);
    }
}