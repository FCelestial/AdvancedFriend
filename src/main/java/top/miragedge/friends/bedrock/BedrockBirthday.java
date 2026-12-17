package top.miragedge.friends.bedrock;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.geysermc.cumulus.form.CustomForm;
import top.miragedge.friends.MiragEdgeFriends;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.logging.Level;

/**
 * BE 生日设置表单（CustomForm）。
 *
 * 下拉选择月/日，提交后设置生日（MM-DD 格式）。
 * 显示当前生日（如有）。
 */
public final class BedrockBirthday {

    private static final String FORM_ID = "birthday";

    private static final List<String> MONTHS = new ArrayList<>(12);
    private static final List<String> DAYS = new ArrayList<>(31);

    static {
        for (int i = 1; i <= 12; i++) {
            MONTHS.add(i + "月");
        }
        for (int i = 1; i <= 31; i++) {
            DAYS.add(i + "日");
        }
    }

    private BedrockBirthday() {
    }

    /**
     * 打开生日设置表单。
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

        // 获取当前生日
        plugin.getBirthdayManager().getBirthday(pid).thenAccept(currentBirthday -> {
            if (!player.isOnline()) {
                return;
            }
            String birthdayStr = (currentBirthday != null && !currentBirthday.isEmpty())
                    ? currentBirthday : "未设置";

            // 解析当前值用于 default 选项
            int defaultMonth = 0;
            int defaultDay = 0;
            if (currentBirthday != null && currentBirthday.matches("\\d{2}-\\d{2}")) {
                try {
                    defaultMonth = Integer.parseInt(currentBirthday.substring(0, 2)) - 1;
                    defaultDay = Integer.parseInt(currentBirthday.substring(3, 5)) - 1;
                } catch (NumberFormatException ignored) {
                }
            }
            // 钳制
            if (defaultMonth < 0 || defaultMonth > 11) {
                defaultMonth = 0;
            }
            if (defaultDay < 0 || defaultDay > 30) {
                defaultDay = 0;
            }

            CustomForm form = CustomForm.builder()
                    .title("§6生日设置")
                    .label("§7当前生日: §d" + birthdayStr + "\n\n§e选择你的生日日期")
                    .dropdown("§a月", MONTHS, defaultMonth)
                    .dropdown("§a日", DAYS, defaultDay)
                    .dropdown("月", MONTHS, defaultMonth)
                    .dropdown("日", DAYS, defaultDay)
                    .validResultHandler((f, response) -> {
                        int monthIdx = response.getDropdown(1);
                        int dayIdx = response.getDropdown(2);
                        // 校验日期合法性（防止 2月31日 等非法日期）
                        try {
                            LocalDate.of(2000, monthIdx + 1, dayIdx + 1);
                        } catch (DateTimeException ex) {
                            plugin.getLogger().log(Level.WARNING,
                                    "Invalid birthday selected by " + pid + ": " + (monthIdx + 1) + "-" + (dayIdx + 1), ex);
                            return;
                        }
                        String mm = String.format("%02d", monthIdx + 1);
                        String dd = String.format("%02d", dayIdx + 1);
                        String date = mm + "-" + dd;

                        plugin.getBirthdayManager().setBirthday(pid, date)
                                .exceptionally(ex -> {
                                    plugin.getLogger().log(Level.SEVERE, "Failed to save birthday for " + pid, ex);
                                    return null;
                                });
                    })
                    .closedResultHandler(() -> {})
                    .build();

            BedrockFormNav.openForm(player, form);
        });
    }
}