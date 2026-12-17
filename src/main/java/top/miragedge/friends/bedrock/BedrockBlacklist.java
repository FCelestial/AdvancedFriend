package top.miragedge.friends.bedrock;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.geysermc.cumulus.form.CustomForm;
import org.geysermc.cumulus.form.ModalForm;
import org.geysermc.cumulus.form.SimpleForm;
import top.miragedge.friends.MiragEdgeFriends;

import java.util.List;
import java.util.UUID;
import java.util.logging.Level;

/**
 * BE 黑名单表单（SimpleForm）。
 *
 * 按钮列表：添加黑名单 | 每个黑名单玩家 | 返回
 * 点击添加 → CustomForm 输入玩家名
 * 点击玩家 → ModalForm 确认移除
 */
public final class BedrockBlacklist {

    private static final String FORM_ID = "blacklist";

    private BedrockBlacklist() {
    }

    /**
     * 打开黑名单表单。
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

        // 获取黑名单列表
        plugin.getBlacklistManager().getBlacklist(pid).thenAccept(blockedList -> {
            if (!player.isOnline()) {
                return;
            }
            var builder = SimpleForm.builder()
                    .title("§c黑名单")
                    .content("§7共 §f" + blockedList.size() + " §7位已屏蔽玩家\n\n§c点击玩家移除黑名单，或添加新玩家");

            // 添加黑名单按钮
            builder.button("§c[+] 添加黑名单");

            for (UUID uid : blockedList) {
                String name = plugin.getFriendManager().getPlayerName(uid);
                builder.button("§c" + name);
            }

            builder.button("§7返回主菜单");

            final List<UUID> blockedUUIDs = blockedList;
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
                        // 添加黑名单
                        openAddBlacklistForm(p, plugin);
                    } else if (idx <= blockedUUIDs.size()) {
                        // 点击已屏蔽玩家 → 确认移除
                        UUID targetUUID = blockedUUIDs.get(idx - 1);
                        String targetName = plugin.getFriendManager().getPlayerName(targetUUID);
                        openRemoveConfirm(p, plugin, targetUUID, targetName);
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
    // 添加黑名单（CustomForm）
    // -----------------------------------------------

    private static void openAddBlacklistForm(Player player, MiragEdgeFriends plugin) {
        UUID pid = player.getUniqueId();

        CustomForm form = CustomForm.builder()
                .title("添加黑名单")
                .label("§7输入要屏蔽的玩家名")
                .input("玩家名", "输入玩家名")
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
                        p.performCommand("friend blacklist add " + name);
                        // 重新打开黑名单
                        open(p, plugin);
                    });
                })
                .closedResultHandler(() -> {})
                .build();

        BedrockFormNav.openForm(player, form);
    }

    // -----------------------------------------------
    // 移除黑名单确认（ModalForm）
    // -----------------------------------------------

    private static void openRemoveConfirm(Player player, MiragEdgeFriends plugin,
                                           UUID targetUUID, String targetName) {
        UUID pid = player.getUniqueId();

        ModalForm form = ModalForm.builder()
                .title("移除黑名单")
                .content("§7确定要移除对 §e" + targetName + " §7的屏蔽吗？")
                .button1("§a确认移除")
                .button2("§7取消")
                .validResultHandler((f, response) -> {
                    Boolean result = response.getResult();
                    if (result == null || !result) {
                        return; // 取消
                    }
                    // 确认移除（直接调用 manager，切换回主线程）
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        plugin.getBlacklistManager().unblockPlayer(pid, targetUUID)
                                .exceptionally(ex -> {
                                    plugin.getLogger().log(Level.SEVERE, "Failed to unblock player for " + pid, ex);
                                    return null;
                                });
                        Player p = Bukkit.getPlayer(pid);
                        if (p != null && p.isOnline()) {
                            open(p, plugin);
                        }
                    });
                })
                .closedResultHandler(() -> {})
                .build();

        BedrockFormNav.openForm(player, form);
    }
}