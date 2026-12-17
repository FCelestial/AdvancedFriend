package top.miragedge.friends.bedrock;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.geysermc.cumulus.form.CustomForm;
import org.geysermc.cumulus.form.ModalForm;
import org.geysermc.cumulus.form.SimpleForm;
import top.miragedge.friends.MiragEdgeFriends;
import top.miragedge.friends.managers.IntimacyManager;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;

/**
 * BE 好友详情表单（SimpleForm）。
 *
 * 展示好友详细信息：
 *   在线状态 / 亲密度 / 生日 / 分组 / 备注
 * 操作按钮：
 *   发送消息 | 传送至好友 | 删除好友 | 设备注 | 设分组 | 队伍邀请 | 返回
 */
public final class BedrockFriendDetail {

    private static final String FORM_ID = "frienddetail";

    private BedrockFriendDetail() {
    }

    /**
     * 打开好友详情表单。
     *
     * @param player     当前玩家
     * @param plugin     插件实例
     * @param friendUUID 好友 UUID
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

        // 并发获取所有需要的数据
        CompletableFuture<Integer> intimacyFuture = plugin.getIntimacyManager().getIntimacy(pid, friendUUID);
        CompletableFuture<String> birthdayFuture = plugin.getBirthdayManager().getBirthday(friendUUID);
        CompletableFuture<String> groupFuture = plugin.getFriendGroupManager().getFriendGroup(pid, friendUUID);
        CompletableFuture<String> noteFuture = plugin.getFriendGroupManager().getNote(pid, friendUUID);

        CompletableFuture.allOf(intimacyFuture, birthdayFuture, groupFuture, noteFuture)
                .thenAccept(v -> {
                    if (!player.isOnline()) {
                        return;
                    }
                    int intimacy = intimacyFuture.join();
                    String birthday = birthdayFuture.join();
                    String group = groupFuture.join();
                    String note = noteFuture.join();

                    SimpleForm form = buildForm(plugin, player, friendUUID, friendName,
                            intimacy, birthday, group, note);
                    BedrockFormNav.openForm(player, form);
                });
    }

    private static SimpleForm buildForm(MiragEdgeFriends plugin, Player player,
                                         UUID friendUUID, String friendName,
                                         int intimacy, String birthday, String group, String note) {
        boolean online = Bukkit.getPlayer(friendUUID) != null;
        String levelName = plugin.getIntimacyManager().getLevelDisplay(intimacy);
        int intimacyLevel = plugin.getIntimacyManager().getIntimacyLevel(intimacy);

        // 构建内容文本
        StringBuilder content = new StringBuilder();
        content.append("§6◆ 玩家信息 ◆\n");
        content.append("§f玩家: §e").append(friendName).append("\n");
        content.append("§f状态: ").append(online ? "§a● 在线" : "§7○ 离线").append("\n");
        content.append("§f亲密度: ").append(levelName).append(" §7(Lv.").append(intimacyLevel).append(")\n");
        if (birthday != null && !birthday.isEmpty()) {
            content.append("§f生日: §d").append(birthday).append("\n");
        }
        if (group != null && !group.isEmpty()) {
            content.append("§f分组: §b").append(group).append("\n");
        }
        if (note != null && !note.isEmpty()) {
            content.append("§f备注: §7").append(note).append("\n");
        }
        // 亲密度进度条
        if (intimacyLevel < 10) {
            double progress = plugin.getIntimacyManager().getLevelProgress(intimacy);
            int pct = (int) (progress * 100);
            content.append("§7进度: §a").append(pct).append("%");
        } else {
            content.append("§6★ 已达最高等级");
        }

        final UUID pid = player.getUniqueId();

        // 动态构建按钮列表（索引即按钮位置）
        var builder = SimpleForm.builder()
                .title("§6好友详情 - " + friendName)
                .content(content.toString());

        // 按钮动作列表：按添加顺序对应点击索引
        java.util.List<java.util.function.Consumer<Player>> actions = new java.util.ArrayList<>();

        // 发送消息
        builder.button("发送消息");
        actions.add(p -> BedrockMessageSend.open(p, plugin, friendUUID));

        // 召唤按钮（仅在线且亲密度≥5）或传送至好友
        if (online && intimacyLevel >= IntimacyManager.LEVEL_SUMMON) {
            builder.button("召唤好友");
            actions.add(p -> {
                Player target = Bukkit.getPlayer(friendUUID);
                if (target != null && target.isOnline()) {
                    plugin.getSummonManager().sendSummonRequest(p, target);
                } else {
                    p.sendMessage("§c该好友当前不在线。");
                }
            });
        } else {
            builder.button("传送至好友");
            actions.add(p -> p.performCommand("tpa " + friendName));
        }

        // 删除好友
        builder.button("删除好友");
        actions.add(p -> openDeleteFriendConfirm(p, plugin, friendUUID, friendName));

        // 设备注
        builder.button("设备注");
        actions.add(p -> openNoteEditor(p, plugin, friendUUID));

        // 设分组
        builder.button("设分组");
        actions.add(p -> openSetGroupForm(p, plugin, friendUUID));

        // 队伍邀请
        builder.button("队伍邀请");
        actions.add(p -> {
            if ("Unknown".equals(friendName)) {
                p.sendMessage("§c无法操作：好友信息不完整");
            } else {
                p.performCommand("friend party invite " + friendName);
            }
        });

        // 离线留言按钮（仅离线且亲密度≥3）
        if (!online && intimacyLevel >= IntimacyManager.LEVEL_OFFLINE_MSG) {
            builder.button("离线留言");
            actions.add(p -> BedrockMessageSend.open(p, plugin, friendUUID));
        }

        // 返回
        builder.button("§7返回");
        actions.add(p -> BedrockFriendList.open(p, plugin));

        final java.util.List<java.util.function.Consumer<Player>> actionList = actions;

        builder.validResultHandler((form, response) -> {
            int idx = response.getClickedButtonId();
            if (idx < 0 || idx >= actionList.size()) {
                return;
            }
            Bukkit.getScheduler().runTask(plugin, () -> {
                Player p = Bukkit.getPlayer(pid);
                if (p == null || !p.isOnline()) {
                    return;
                }
                actionList.get(idx).accept(p);
            });
        })
        .closedResultHandler(() -> {});

        return builder.build();
    }

    // -----------------------------------------------
    // 删除好友确认（ModalForm）
    // -----------------------------------------------

    private static void openDeleteFriendConfirm(Player player, MiragEdgeFriends plugin,
                                                 UUID friendUUID, String friendName) {
        UUID pid = player.getUniqueId();
        ModalForm form = ModalForm.builder()
                .title("删除好友")
                .content("§c确定要删除好友 §e" + friendName + " §c吗？\n此操作不可撤销。")
                .button1("§a确认删除")
                .button2("§7取消")
                .validResultHandler((f, response) -> {
                    Boolean result = response.getResult();
                    if (result == null || !result) {
                        return; // 取消
                    }
                    // 确认删除
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        Player p = Bukkit.getPlayer(pid);
                        if (p == null || !p.isOnline()) {
                            return;
                        }
                        if ("Unknown".equals(friendName)) {
                            p.sendMessage("§c无法操作：好友信息不完整");
                            return;
                        }
                        p.performCommand("friend remove " + friendName);
                    });
                })
                .closedResultHandler(() -> {})
                .build();
        BedrockFormNav.openForm(player, form);
    }

    // -----------------------------------------------
    // 设备注（CustomForm）
    // -----------------------------------------------

    private static void openNoteEditor(Player player, MiragEdgeFriends plugin, UUID friendUUID) {
        UUID pid = player.getUniqueId();
        UUID fid = friendUUID;

        // 先获取当前备注
        plugin.getFriendGroupManager().getNote(pid, fid).thenAccept(currentNote -> {
            if (!player.isOnline()) {
                return;
            }
            String placeholder = currentNote != null && !currentNote.isEmpty()
                    ? currentNote : "请输入备注内容";
            CustomForm form = CustomForm.builder()
                    .title("设备注")
                    .label("§7为好友添加备注")
                    .input("备注内容", placeholder)
                    .validResultHandler((f, response) -> {
                        String note = response.getInput(1);
                        if (note == null) {
                            return;
                        }
                        String trimmedNote = note.trim();
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            Player p = Bukkit.getPlayer(pid);
                            if (p == null || !p.isOnline()) {
                                return;
                            }
                            if (trimmedNote.isEmpty()) {
                                plugin.getFriendGroupManager().setNote(pid, fid, "")
                                        .exceptionally(ex -> {
                                            plugin.getLogger().log(Level.SEVERE, "Failed to save note for " + pid, ex);
                                            return null;
                                        });
                            } else {
                                plugin.getFriendGroupManager().setNote(pid, fid, trimmedNote)
                                        .exceptionally(ex -> {
                                            plugin.getLogger().log(Level.SEVERE, "Failed to save note for " + pid, ex);
                                            return null;
                                        });
                            }
                            // 重新打开详情
                            open(p, plugin, fid);
                        });
                    })
                    .closedResultHandler(() -> {})
                    .build();
            BedrockFormNav.openForm(player, form);
        });
    }

    // -----------------------------------------------
    // 设分组（SimpleForm 选择分组）
    // -----------------------------------------------

    private static void openSetGroupForm(Player player, MiragEdgeFriends plugin, UUID friendUUID) {
        UUID pid = player.getUniqueId();
        UUID fid = friendUUID;

        plugin.getFriendGroupManager().getGroups(pid).thenAccept(groups -> {
            if (!player.isOnline()) {
                return;
            }
            var builder = SimpleForm.builder()
                    .title("选择分组")
                    .content("§7选择一个分组");

            // 添加"取消分组"选项
            builder.button("§7取消分组");

            for (String g : groups) {
                builder.button("§b" + g);
            }

            builder.button("§7返回");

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
                        // 取消分组
                        plugin.getFriendGroupManager().setFriendGroup(pid, fid, "")
                                .exceptionally(ex -> {
                                    plugin.getLogger().log(Level.SEVERE, "Failed to set friend group for " + pid, ex);
                                    return null;
                                });
                    } else if (idx <= groupList.size()) {
                        String selected = groupList.get(idx - 1);
                        plugin.getFriendGroupManager().setFriendGroup(pid, fid, selected)
                                .exceptionally(ex -> {
                                    plugin.getLogger().log(Level.SEVERE, "Failed to set friend group for " + pid, ex);
                                    return null;
                                });
                    } else {
                        // 返回
                        open(p, plugin, fid);
                        return;
                    }
                    // 重新打开详情
                    open(p, plugin, fid);
                });
            });

            BedrockFormNav.openForm(player, builder.closedResultHandler(() -> {}).build());
        });
    }
}