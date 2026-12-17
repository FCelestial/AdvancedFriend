package top.miragedge.friends.bedrock;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.geysermc.cumulus.form.Form;
import org.geysermc.floodgate.api.FloodgateApi;
import org.geysermc.floodgate.api.player.FloodgatePlayer;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * BE 表单导航。
 *
 * 职责：
 *   1. 检测 Floodgate 可用性 / 是否为基岩版玩家。
 *   2. 通过 Floodgate Cumulus API 发送表单（线程安全，可从 Netty/异步线程调用）。
 *   3. 维护每个玩家的表单 ID 导航栈，供返回/重开使用。
 *
 * 所有中间方法均对 Floodgate 不可用的情况做静默降级，不影响 JE 玩家。
 */
public final class BedrockFormNav {

    /** 每个玩家的表单导航栈（最近打开的表单在栈顶）。 */
    private static final Map<UUID, Deque<String>> STACKS = new ConcurrentHashMap<>();

    private BedrockFormNav() {
    }

    // -----------------------------------------------
    // Floodgate 可用性检测
    // -----------------------------------------------

    /** 检测 Floodgate 插件是否已安装并启用。 */
    public static boolean isFloodgateAvailable() {
        return Bukkit.getPluginManager().getPlugin("floodgate") != null
                && Bukkit.getPluginManager().isPluginEnabled("floodgate");
    }

    /** 判断某玩家是否为基岩版（Floodgate）玩家。 */
    public static boolean isBedrockPlayer(UUID uuid) {
        if (uuid == null || !isFloodgateAvailable()) {
            return false;
        }
        try {
            return FloodgateApi.getInstance().getPlayer(uuid) != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    // -----------------------------------------------
    // 表单发送
    // -----------------------------------------------

    /**
     * 向基岩版玩家发送表单。
     * 非基岩版 / Floodgate 不可用时静默不发送（不影响 JE 玩家）。
     * 线程安全：Floodgate 的 sendForm 可从 Netty/异步线程调用。
     */
    public static void openForm(Player player, Form form) {
        if (player == null || !player.isOnline() || form == null || !isFloodgateAvailable()) {
            return;
        }
        try {
            FloodgatePlayer fp = FloodgateApi.getInstance().getPlayer(player.getUniqueId());
            if (fp != null) {
                fp.sendForm(form);
            }
        } catch (Throwable ignored) {
            // 静默忽略，不影响其它功能
        }
    }

    // -----------------------------------------------
    // 导航栈
    // -----------------------------------------------

    /** 将某表单 ID 压入玩家导航栈。 */
    public static void push(UUID uuid, String formId) {
        if (uuid == null) {
            return;
        }
        STACKS.computeIfAbsent(uuid, k -> new ArrayDeque<>()).addLast(formId);
    }

    /** 弹出并返回玩家导航栈顶的表单 ID（若无则返回 empty）。 */
    public static Optional<String> pop(UUID uuid) {
        Deque<String> stack = STACKS.get(uuid);
        if (stack == null || stack.isEmpty()) {
            return Optional.empty();
        }
        return Optional.ofNullable(stack.pollLast());
    }

    /** 返回上一个（栈顶）表单 ID，但不弹出。 */
    public static Optional<String> reopen(UUID uuid) {
        Deque<String> stack = STACKS.get(uuid);
        if (stack == null || stack.isEmpty()) {
            return Optional.empty();
        }
        return Optional.ofNullable(stack.peekLast());
    }

    /** 清空玩家导航栈（玩家退出时调用，防止内存泄漏）。 */
    public static void clear(UUID uuid) {
        if (uuid != null) {
            STACKS.remove(uuid);
        }
    }
}