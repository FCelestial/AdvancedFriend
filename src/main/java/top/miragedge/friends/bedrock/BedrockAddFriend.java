package top.miragedge.friends.bedrock;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.geysermc.cumulus.form.CustomForm;
import top.miragedge.friends.MiragEdgeFriends;

import java.util.UUID;

/**
 * BE 添加好友表单（CustomForm）。
 *
 * 输入玩家名后执行 /friend add <name>。
 * 关闭表单（不提交）时自动回到主菜单。
 */
public final class BedrockAddFriend {

    private static final String FORM_ID = "addfriend";

    private BedrockAddFriend() {
    }

    /**
     * 打开添加好友表单。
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

        CustomForm form = CustomForm.builder()
                .title("§6添加好友")
                .label("§7输入要添加的玩家名\n\n§e提示: 对方需要接受你的请求才能成为好友")
                .input("§a玩家名", "请输入玩家名")
                .validResultHandler((f, response) -> {
                    String input = response.getInput(1);
                    if (input == null || input.trim().isEmpty()) {
                        return;
                    }
                    String name = input.trim();
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        Player p = Bukkit.getPlayer(pid);
                        if (p == null || !p.isOnline()) {
                            return;
                        }
                        p.performCommand("friend add " + name);
                    });
                })
                .closedResultHandler(() -> {})
                .build();

        BedrockFormNav.openForm(player, form);
    }
}