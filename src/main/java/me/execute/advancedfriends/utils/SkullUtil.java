package me.execute.advancedfriends.utils;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.UUID;

/**
 * Utility class for creating player skull items.
 * Uses the Bukkit SkullMeta API; textures are loaded lazily by the server.
 */
public final class SkullUtil {

    private SkullUtil() {}

    /**
     * Creates a player head {@link ItemStack} for the given UUID.
     * The display name and lore are NOT set here — use {@link ItemBuilder} for that.
     *
     * @param playerName display name (for fallback if UUID lookup fails)
     * @param playerUUID the player's UUID
     * @return a PLAYER_HEAD ItemStack with the skin applied
     */
    public static ItemStack createSkull(String playerName, UUID playerUUID) {
        ItemStack skull = new ItemStack(Material.PLAYER_HEAD, 1);
        SkullMeta meta = (SkullMeta) skull.getItemMeta();

        if (meta != null) {
            OfflinePlayer offlinePlayer = Bukkit.getOfflinePlayer(playerUUID);
            meta.setOwningPlayer(offlinePlayer);
            skull.setItemMeta(meta);
        }

        return skull;
    }

    /**
     * Returns a lightweight SkullUtil reference for chaining with ItemBuilder.
     * The actual skull data is applied in {@link #getSkull(String, UUID, ItemStack, ItemMeta)}.
     */
    public static SkullUtil getSkull(String playerName, UUID playerUUID) {
        return new SkullUtil();
    }

    /**
     * Applies skull ownership to an existing PLAYER_HEAD item and its meta.
     * Called from {@link ItemBuilder#buildWithSkull(String, UUID)}.
     *
     * @param playerName player's name
     * @param playerUUID player's UUID
     * @param skull      the item stack (must be PLAYER_HEAD)
     * @param meta       the item meta (will be cast to SkullMeta)
     * @return the updated item stack
     */
    public static ItemStack getSkull(String playerName, UUID playerUUID, ItemStack skull, ItemMeta meta) {
        if (meta instanceof SkullMeta skullMeta) {
            OfflinePlayer offlinePlayer = Bukkit.getOfflinePlayer(playerUUID);
            skullMeta.setOwningPlayer(offlinePlayer);
            skull.setItemMeta(skullMeta);
        }
        return skull;
    }
}
