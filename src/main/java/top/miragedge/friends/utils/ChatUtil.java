package top.miragedge.friends.utils;

import top.miragedge.friends.MiragEdgeFriends;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Utility class for chat formatting, messaging and sound effects.
 * Supports:
 *   - Standard & colour codes
 *   - Hex colours:   &#RRGGBB
 *   - Gradients:     <gradient:#start:#end>text</gradient>
 *   - Bedrock (Geyser) detection: Bedrock players only get & codes, no gradient/hex
 */
public final class ChatUtil {

    private ChatUtil() {}

    // Matches &#RRGGBB
    private static final Pattern HEX_PATTERN =
            Pattern.compile("&#([0-9A-Fa-f]{6})");

    // Matches <gradient:#RRGGBB:#RRGGBB>text</gradient>
    private static final Pattern GRADIENT_PATTERN =
            Pattern.compile("<gradient:#([0-9A-Fa-f]{6}):#([0-9A-Fa-f]{6})>(.*?)</gradient>",
                    Pattern.DOTALL);

    // Geyser Bedrock player UUID prefix (Floodgate uses 00000000-0000-0000-0009-)
    private static final String BEDROCK_UUID_PREFIX = "00000000-0000-0000-0009-";

    /**
     * Checks whether a player is a Bedrock Edition player (Geyser).
     * Detected by UUID starting with the Geyser prefix.
     *
     * @param player the player to check
     * @return true if the player is a Bedrock player
     */
    public static boolean isBedrockPlayer(Player player) {
        if (player == null) return false;
        return player.getUniqueId().toString().startsWith(BEDROCK_UUID_PREFIX);
    }

    /**
     * Translates & colour codes, &#hex codes, and gradient tags into
     * Minecraft legacy colour codes (section sign format).
     * Full processing — suitable for Java Edition players.
     *
     * @param text raw text
     * @return formatted string
     */
    public static String colorize(String text) {
        if (text == null) return "";

        // 1. Process gradients first
        text = applyGradients(text);

        // 2. Process hex colours  &#RRGGBB
        Matcher hexMatcher = HEX_PATTERN.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (hexMatcher.find()) {
            hexMatcher.appendReplacement(sb, hexToLegacy(hexMatcher.group(1)));
        }
        hexMatcher.appendTail(sb);
        text = sb.toString();

        // 3. Translate & codes
        return text.replace("&", "\u00A7");
    }

    /**
     * Translates & colour codes only for a specific player.
     * Bedrock (Geyser) players get only & code translation — gradient and hex
     * tags are stripped down to their inner text. Java players get full processing.
     *
     * @param text   raw text
     * @param player the target player
     * @return formatted string suitable for the player's edition
     */
    public static String colorize(String text, Player player) {
        if (text == null) return "";
        if (player != null && isBedrockPlayer(player)) {
            // Bedrock: strip gradient tags to inner text, strip hex codes, then translate & codes
            text = stripGradients(text);
            text = stripHex(text);
            return text.replace("&", "\u00A7");
        }
        // Java: full processing
        return colorize(text);
    }

    /**
     * Strips &lt;gradient...&gt;text&lt;/gradient&gt; tags, keeping only the inner text.
     */
    private static String stripGradients(String text) {
        return GRADIENT_PATTERN.matcher(text).replaceAll("$3");
    }

    /**
     * Strips &#RRGGBB hex colour codes from the text.
     */
    private static String stripHex(String text) {
        return HEX_PATTERN.matcher(text).replaceAll("");
    }

    /**
     * Converts a 6-char hex string to the legacy \u00A7x\u00A7R\u00A7R\u00A7G\u00A7G\u00A7B\u00A7B format.
     */
    private static String hexToLegacy(String hex) {
        StringBuilder sb = new StringBuilder("\u00A7x");
        for (char c : hex.toCharArray()) {
            sb.append('\u00A7').append(c);
        }
        return sb.toString();
    }

    /**
     * Applies gradient colouring to all <gradient:#start:#end>text</gradient> tags.
     */
    private static String applyGradients(String text) {
        Matcher m = GRADIENT_PATTERN.matcher(text);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String startHex = m.group(1);
            String endHex   = m.group(2);
            String content  = m.group(3);
            m.appendReplacement(sb, Matcher.quoteReplacement(
                    buildGradient(content, startHex, endHex)
            ));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /**
     * Builds a gradient string by interpolating hex colour per character.
     * No java.awt dependency — manual RGB parsing.
     */
    private static String buildGradient(String text, String startHex, String endHex) {
        if (text.isEmpty()) return text;

        int sr = Integer.parseInt(startHex.substring(0, 2), 16);
        int sg = Integer.parseInt(startHex.substring(2, 4), 16);
        int sb2 = Integer.parseInt(startHex.substring(4, 6), 16);

        int er = Integer.parseInt(endHex.substring(0, 2), 16);
        int eg = Integer.parseInt(endHex.substring(2, 4), 16);
        int eb = Integer.parseInt(endHex.substring(4, 6), 16);

        StringBuilder result = new StringBuilder();
        int len = text.length();

        for (int i = 0; i < len; i++) {
            double ratio = (len == 1) ? 0.0 : (double) i / (len - 1);
            int r = (int) (sr + ratio * (er - sr));
            int g = (int) (sg + ratio * (eg - sg));
            int b = (int) (sb2 + ratio * (eb - sb2));

            // Build hex string without String.format to avoid any language-level issues
            String hex = toHex2(r) + toHex2(g) + toHex2(b);
            result.append(hexToLegacy(hex)).append(text.charAt(i));
        }
        return result.toString();
    }

    /** Converts an int 0-255 to a 2-char uppercase hex string without String.format. */
    private static String toHex2(int value) {
        value = Math.max(0, Math.min(255, value));
        char[] hex = {'0','1','2','3','4','5','6','7','8','9','a','b','c','d','e','f'};
        return "" + hex[value >> 4] + hex[value & 0xF];
    }

    // -----------------------------------------------
    // Messaging helpers
    // -----------------------------------------------

    /**
     * Sends a prefixed message to a player.
     * Prefix is colorized separately and reset char appended before message.
     * Automatically adapts to Bedrock (Geyser) players.
     */
    public static void sendPrefixed(Player player, String message) {
        if (player == null || message == null) return;
        String prefix  = colorize(getPrefix(), player);
        String content = colorize("&f" + message, player);
        player.sendMessage(prefix + "\u00A7r\u00A7f" + content);
    }

    /**
     * Sends a message without the plugin prefix.
     * Automatically adapts to Bedrock (Geyser) players.
     */
    public static void send(Player player, String message) {
        if (player == null || message == null) return;
        player.sendMessage(colorize(message, player));
    }

    /**
     * Sends a friend request notification with clickable [ACCEPT] and [DENY] buttons.
     * Bedrock players receive a plain text message instead of clickable components.
     */
    public static void sendFriendRequestNotification(Player target, String senderName) {
        MiragEdgeFriends plugin = MiragEdgeFriends.getInstance();
        String prefix  = getPrefix();

        String requestMsg = plugin.getConfig().getString(
                "messages.request-received", "&e%player% &f向你发送了好友请求！"
        ).replace("%player%", senderName);

        if (isBedrockPlayer(target)) {
            // Bedrock: plain text message with [ACCEPT] / [DENY] as text
            String message = colorize(prefix + "&r&f " + requestMsg + " &a[接受] &7| &c[拒绝]", target);
            target.sendMessage(message);
            return;
        }

        // Java: clickable components
        TextComponent main = new TextComponent(colorize(prefix) + "§r§f " + colorize("&f" + requestMsg + " "));

        TextComponent accept = new TextComponent(colorize("&a[接受]"));
        accept.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                new ComponentBuilder(colorize(plugin.getConfig().getString(
                        "messages.request-accept-hover", "&a点击接受"))).create()));
        accept.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                "/friend accept " + senderName));

        TextComponent space = new TextComponent(colorize(" &7| "));

        TextComponent deny = new TextComponent(colorize("&c[拒绝]"));
        deny.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                new ComponentBuilder(colorize(plugin.getConfig().getString(
                        "messages.request-deny-hover", "&c点击拒绝"))).create()));
        deny.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                "/friend deny " + senderName));

        main.addExtra(accept);
        main.addExtra(space);
        main.addExtra(deny);

        target.spigot().sendMessage(main);
    }

    /**
     * Plays a sound from the config by its name. Silently ignores invalid names.
     */
    public static void playSound(Player player, String soundName) {
        if (player == null || soundName == null || soundName.isEmpty()) return;
        if (!MiragEdgeFriends.getInstance().getConfig().getBoolean("sounds.enabled", true)) return;
        try {
            Sound sound = Sound.valueOf(soundName.toUpperCase());
            player.playSound(player.getLocation(), sound, 1.0f, 1.0f);
        } catch (IllegalArgumentException ignored) {}
    }

    /**
     * Returns the configured plugin prefix.
     */
    public static String getPrefix() {
        return MiragEdgeFriends.getInstance().getConfig()
                .getString("messages.prefix", "<gradient:#FF8C00:#FFD700>好友 >></gradient>");
    }

    /**
     * Returns the configured party prefix.
     * Falls back to the main prefix if not set.
     */
    public static String getPartyPrefix() {
        String partyPrefix = MiragEdgeFriends.getInstance().getConfig()
                .getString("messages.party-prefix", "");
        if (partyPrefix == null || partyPrefix.isEmpty()) return getPrefix();
        return partyPrefix;
    }

    /**
     * Sends a prefixed party message to a player.
     * Automatically adapts to Bedrock (Geyser) players.
     */
    public static void sendPartyPrefixed(Player player, String message) {
        if (player == null || message == null) return;
        String prefix  = colorize(getPartyPrefix(), player);
        String content = colorize("&f" + message, player);
        player.sendMessage(prefix + "\u00A7r\u00A7f" + content);
    }

    /**
     * Replaces %player% in a config message and colorizes it.
     * Uses the standard (full) colorize for general use.
     */
    public static String getMessage(String key, String player) {
        String raw = MiragEdgeFriends.getInstance().getConfig().getString(key, "");
        return colorize(raw.replace("%player%", player));
    }
}