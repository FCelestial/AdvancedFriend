package top.miragedge.friends.gui;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Maintains a per-player stack of GUI page IDs to support back navigation.
 *
 * <p>When a player opens a new page, the current page is pushed onto the stack.
 * When a player clicks "back", {@link #pop(UUID)} returns the previous page ID
 * so the caller can reopen it.</p>
 *
 * <p>Page IDs are simple strings (see the constants in this class).</p>
 */
public final class GuiNavigator {

    /** Main menu page ID. */
    public static final String PAGE_MAIN        = "main";
    /** Friend list page ID. */
    public static final String PAGE_FRIEND_LIST = "friend_list";
    /** Friend detail page ID. */
    public static final String PAGE_FRIEND_DETAIL = "friend_detail";
    /** Pending friend requests page ID. */
    public static final String PAGE_REQUESTS    = "requests";
    /** Settings page ID. */
    public static final String PAGE_SETTINGS    = "settings";
    /** Birthday page ID. */
    public static final String PAGE_BIRTHDAY    = "birthday";
    /** Group management page ID. */
    public static final String PAGE_GROUPS      = "groups";
    /** Blacklist page ID. */
    public static final String PAGE_BLACKLIST   = "blacklist";
    /** Add friend page ID. */
    public static final String PAGE_ADD_FRIEND  = "add_friend";
    /** Offline messages page ID. */
    public static final String PAGE_OFFLINE_MESSAGES = "offline_messages";
    /** Summon confirm page ID. */
    public static final String PAGE_SUMMON_CONFIRM   = "summon_confirm";

    private final Map<UUID, Deque<String>> stackMap = new ConcurrentHashMap<>();

    /**
     * Pushes the current page ID onto the given player's stack.
     * This should be called BEFORE opening a new page, so the back button
     * can return to the previous page.
     *
     * @param playerUUID the player's UUID
     * @param pageId     the current page ID being navigated away from
     */
    public void push(UUID playerUUID, String pageId) {
        stackMap.computeIfAbsent(playerUUID, k -> new ArrayDeque<>()).push(pageId);
    }

    /**
     * Pops the previous page ID off the stack.
     *
     * @param playerUUID the player's UUID
     * @return the previous page ID, or empty if the stack is empty
     */
    public Optional<String> pop(UUID playerUUID) {
        Deque<String> stack = stackMap.get(playerUUID);
        if (stack == null || stack.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(stack.pop());
    }

    /**
     * Peeks at the top of the stack without removing it.
     *
     * @param playerUUID the player's UUID
     * @return the most recently pushed page ID, or empty if none
     */
    public Optional<String> peek(UUID playerUUID) {
        Deque<String> stack = stackMap.get(playerUUID);
        if (stack == null || stack.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(stack.peek());
    }

    /**
     * Clears all navigation state for a player.
     * Should be called when a player quits or closes the GUI entirely.
     *
     * @param playerUUID the player's UUID
     */
    public void clear(UUID playerUUID) {
        stackMap.remove(playerUUID);
    }

    /**
     * Returns the previous page ID and navigates to it, removing it from the stack.
     * If the stack is empty, returns the main menu page ID.
     *
     * @param playerUUID the player's UUID
     * @return the page ID to navigate to
     */
    public String navigateBack(UUID playerUUID) {
        Deque<String> stack = stackMap.get(playerUUID);
        if (stack != null && !stack.isEmpty()) {
            String prev = stack.pop();
            if (prev != null) return prev;
        }
        return PAGE_MAIN;
    }
}