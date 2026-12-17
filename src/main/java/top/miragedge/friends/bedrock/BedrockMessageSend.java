package top.miragedge.friends.bedrock;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.geysermc.cumulus.form.CustomForm;
import top.miragedge.friends.MiragEdgeFriends;

import java.util.UUID;

/**
 * BE 发送消息表单（CustomForm）。
 *
 * 输入消息内容，提交后执行 /fmsg <好友名> <消息>。
 */
public final class BedrockMessageSend {

    private static final String FORM_ID = "messagesend";

    private BedrockMessageSend() {
    }

    /**
     * 打开发送消息表单。
     *
     * @param player     当前玩家
     * @param plugin     插件实例
     * @param friendUUID 目标好友 UUID
     */
    public static void open(Player player, MiragEdgeFriends plugin, UUID friendUUID) {
        if (player == null || !player.isOnline() || friendUUID == null) {
            return;
        }
        UUID pid = player.getUniqueId();
        if (!BedrockFormNav.isBedrockPlayer(pid)) {
            return;
        }
        BedrockFormNav.push(pid, FORM_ID);

        String friendName = plugin.getFriendManager().getPlayerName(friendUUID);

        CustomForm form = CustomForm.builder()
                .title("§6发送消息 - " + friendName)
                .label("§7输入要发送的消息内容\n\n§e消息将直接发送给好友")
                .input("§a消息内容", "输入消息...")
                .validResultHandler((f, response) -> {
                    String message = response.getInput(1);
                    if (message == null || message.trim().isEmpty()) {
                        return;
                    }
                    String msg = message.trim();
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        Player p = Bukkit.getPlayer(pid);
                        if (p == null || !p.isOnline()) {
                            return;
                        }
                        p.performCommand("fmsg " + friendName + " " + msg);
                    });
                })
                .closedResultHandler(() -> {})
                .build();

        BedrockFormNav.openForm(player, form);
    }
}