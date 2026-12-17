package top.miragedge.friends.bedrock;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.geysermc.cumulus.form.SimpleForm;
import top.miragedge.friends.MiragEdgeFriends;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * BE 好友列表表单（SimpleForm）。
 *
 * 异步获取好友列表后构建表单，每个好友显示：
 *   玩家名 + [在线]/[离线] + 亲密度等级
 * 底部按钮：返回主菜单
 */
public final class BedrockFriendList {

    private static final String FORM_ID = "friendlist";

    private BedrockFriendList() {
    }

    /**
     * 打开好友列表表单。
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

        // 阶段1：获取好友列表
        plugin.getFriendManager().getFriends(pid).thenAccept(friendSet -> {
            if (!player.isOnline()) {
                return;
            }
            // 排序：在线优先，再按名字
            List<UUID> friends = new ArrayList<>(friendSet);
            friends.sort((a, b) -> {
                boolean ao = Bukkit.getPlayer(a) != null;
                boolean bo = Bukkit.getPlayer(b) != null;
                if (ao != bo) {
                    return ao ? -1 : 1;
                }
                String na = plugin.getFriendManager().getPlayerName(a);
                String nb = plugin.getFriendManager().getPlayerName(b);
                return na.compareToIgnoreCase(nb);
            });

            // 阶段2：获取亲密度数据
            plugin.getIntimacyManager().getIntimacies(pid).thenAccept(intimacies -> {
                if (!player.isOnline()) {
                    return;
                }
                SimpleForm form = buildForm(plugin, player, friends, intimacies);
                BedrockFormNav.openForm(player, form);
            });
        }).exceptionally(ex -> {
            plugin.getLogger().log(Level.SEVERE, "Failed to load friend list for " + pid, ex);
            return null;
        });
    }

    private static SimpleForm buildForm(MiragEdgeFriends plugin, Player player,
                                         List<UUID> friends, Map<UUID, Integer> intimacies) {
        var builder = SimpleForm.builder()
                .title("好友列表")
                .content("§7共 " + friends.size() + " 位好友  点击查看详情");

        final UUID pid = player.getUniqueId();

        for (UUID uid : friends) {
            String name = plugin.getFriendManager().getPlayerName(uid);
            boolean online = Bukkit.getPlayer(uid) != null;
            int inti = intimacies.getOrDefault(uid, 0);
            String level = plugin.getIntimacyManager().getLevelDisplay(inti);
            String status = online ? "§a[在线]" : "§7[离线]";
            builder.button(name + " " + status + " §f" + level);
        }

        // 返回按钮
        builder.button("§7返回主菜单");

        final List<UUID> friendList = friends;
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
                if (idx == friendList.size()) {
                    // 返回主菜单
                    BedrockMainMenu.open(p, plugin);
                } else if (idx < friendList.size()) {
                    UUID friendUUID = friendList.get(idx);
                    BedrockFriendDetail.open(p, plugin, friendUUID);
                }
            });
        });

        builder.closedResultHandler(() -> {});

        return builder.build();
    }
}