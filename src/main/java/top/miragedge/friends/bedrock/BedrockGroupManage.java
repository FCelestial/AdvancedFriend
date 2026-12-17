package top.miragedge.friends.bedrock;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.geysermc.cumulus.form.CustomForm;
import org.geysermc.cumulus.form.SimpleForm;
import top.miragedge.friends.MiragEdgeFriends;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;

/**
 * BE 分组管理表单（SimpleForm）。
 *
 * 按钮列表：创建分组 | 每个已有分组 | 返回
 * 点击创建 → CustomForm 输入分组名
 * 点击分组 → SimpleForm 显示该分组成员
 */
public final class BedrockGroupManage {

    private static final String FORM_ID = "groupmanage";

    private BedrockGroupManage() {
    }

    /**
     * 打开分组管理表单。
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

        // 获取已有分组
        plugin.getFriendGroupManager().getGroups(pid).thenAccept(groups -> {
            if (!player.isOnline()) {
                return;
            }
            var builder = SimpleForm.builder()
                    .title("§6分组管理")
                    .content("§7共 §f" + groups.size() + " §7个分组\n\n§e点击分组查看成员，也可创建新分组");

            // 创建分组按钮
            builder.button("§a[+] 创建分组");

            for (String g : groups) {
                builder.button("§b" + g);
            }

            builder.button("§7返回主菜单");

            final List<String> groupList = groups;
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
                    if (idx == 0) {
                        // 创建分组
                        openCreateGroupForm(p, plugin);
                    } else if (idx <= groupList.size()) {
                        // 查看分组成员
                        String selectedGroup = groupList.get(idx - 1);
                        openGroupMembersForm(p, plugin, selectedGroup);
                    } else {
                        // 返回主菜单
                        BedrockMainMenu.open(p, plugin);
                    }
                });
            });

            BedrockFormNav.openForm(player, builder.closedResultHandler(() -> {}).build());
        });
    }

    // -----------------------------------------------
    // 创建分组（CustomForm）
    // -----------------------------------------------

    private static void openCreateGroupForm(Player player, MiragEdgeFriends plugin) {
        UUID pid = player.getUniqueId();

        CustomForm form = CustomForm.builder()
                .title("创建分组")
                .label("§7请输入新分组的名称")
                .input("分组名", "输入分组名")
                .validResultHandler((f, response) -> {
                    String input = response.getInput(1);
                    if (input == null || input.trim().isEmpty()) {
                        return;
                    }
                    String groupName = input.trim();
                    // 切换回主线程执行数据库写入
                    Bukkit.getScheduler().runTask(plugin, () ->
                        plugin.getFriendGroupManager().createGroup(pid, groupName)
                                .exceptionally(ex -> {
                                    plugin.getLogger().log(Level.SEVERE, "Failed to create group for " + pid, ex);
                                    return null;
                                })
                    );
                })
                .closedResultHandler(() -> {})
                .build();

        BedrockFormNav.openForm(player, form);
    }

    // -----------------------------------------------
    // 查看分组成员（SimpleForm）
    // -----------------------------------------------

    private static void openGroupMembersForm(Player player, MiragEdgeFriends plugin, String groupName) {
        UUID pid = player.getUniqueId();

        plugin.getFriendGroupManager().getGroupMembers(pid, groupName).thenAccept(members -> {
            if (!player.isOnline()) {
                return;
            }
            var builder = SimpleForm.builder()
                    .title("分组 - " + groupName)
                    .content("§7共 " + members.size() + " 位成员");

            for (UUID uid : members) {
                String name = plugin.getFriendManager().getPlayerName(uid);
                boolean online = Bukkit.getPlayer(uid) != null;
                String status = online ? "§a[在线]" : "§7[离线]";
                builder.button(name + " " + status);
            }

            builder.button("§7返回分组管理");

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
                    if (idx == members.size()) {
                        // 返回分组管理
                        open(p, plugin);
                    } else if (idx < members.size()) {
                        // 点击成员 → 查看详情
                        UUID friendUUID = members.get(idx);
                        BedrockFriendDetail.open(p, plugin, friendUUID);
                    }
                });
            });

            BedrockFormNav.openForm(player, builder.closedResultHandler(() -> {}).build());
        });
    }
}