package top.miragedge.friends.bedrock;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.geysermc.cumulus.form.ModalForm;
import top.miragedge.friends.MiragEdgeFriends;

import java.util.UUID;

/**
 * BE 召唤确认表单（ModalForm）。
 *
 * 当好友发起召唤请求时，向被召唤的基岩版玩家弹出确认表单，
 * 接受则将玩家传送至召唤者身边，拒绝则取消。
 */
public final class BedrockSummonConfirm {

    private BedrockSummonConfirm() {}

    /**
     * 打开召唤确认表单。
     *
     * @param player       被召唤的基岩版玩家
     * @param plugin       插件实例
     * @param summonerName 召唤者名称
     * @param summonerUuid 召唤者 UUID
     */
    public static void open(Player player, MiragEdgeFriends plugin,
                            String summonerName, UUID summonerUuid) {
        if (player == null || !player.isOnline()) return;
        final UUID pid = player.getUniqueId();

        ModalForm form = ModalForm.builder()
                .title("§6召唤确认")
                .content("§e" + summonerName + " §7想要召唤你到 TA 身边。\n\n§7是否接受？\n\n§a接受后将被传送到 §e" + summonerName + " §7身边")
                .button1("§a接受")
                .button2("§c拒绝")
                .validResultHandler((f, response) -> {
                    Boolean result = response.getResult();
                    if (result == null) return;
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        Player p = Bukkit.getPlayer(pid);
                        if (p == null || !p.isOnline()) return;
                        if (result) {
                            // 接受
                            plugin.getSummonManager().acceptSummon(p);
                        } else {
                            // 拒绝
                            plugin.getSummonManager().declineSummon(p);
                        }
                    });
                })
                .closedResultHandler(() -> {})
                .build();

        BedrockFormNav.openForm(player, form);
    }
}