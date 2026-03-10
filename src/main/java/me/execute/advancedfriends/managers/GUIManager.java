package me.execute.advancedfriends.managers;

import me.execute.advancedfriends.AdvancedFriends;
import me.execute.advancedfriends.utils.ChatUtil;
import me.execute.advancedfriends.utils.ItemBuilder;
import me.execute.advancedfriends.utils.SkullUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.*;

/**
 * Builds paginated friend GUI inventories.
 *
 * Layout (54-slot):
 *   Slots 0–44 → friend heads (up to 45 per page)
 *   Slot  45-47, 51-53 → decorative border items
 *   Slot  48 → Previous page
 *   Slot  49 → Info / page indicator
 *   Slot  50 → Next page
 */
public class GUIManager {

    private final AdvancedFriends plugin;

    /** Tracks which page each player is viewing. */
    private final Map<UUID, Integer> playerPages = new HashMap<>();

    public GUIManager(AdvancedFriends plugin) {
        this.plugin = plugin;
    }

    // -----------------------------------------------
    // Public API
    // -----------------------------------------------

    /**
     * Opens the friends GUI for the given player, loading friend data async.
     *
     * @param player the player to open the GUI for
     */
    public void openGUI(Player player) {
        openGUI(player, 0);
    }

    /**
     * Opens the friends GUI at a specific page.
     *
     * @param player the player
     * @param page   zero-indexed page number
     */
    public void openGUI(Player player, int page) {
        playerPages.put(player.getUniqueId(), page);

        ChatUtil.playSound(player, plugin.getConfig().getString("sounds.gui-open", "ITEM_BOOK_PAGE_TURN"));

        // Fetch friends asynchronously, then build GUI on main thread
        plugin.getFriendManager().getFriends(player.getUniqueId()).thenAccept(friendUUIDs -> {
            List<UUID> sorted = sortFriends(new ArrayList<>(friendUUIDs));

            Bukkit.getScheduler().runTask(plugin, () ->
                    buildAndOpen(player, sorted, page)
            );
        });
    }

    /**
     * Returns the page a player is currently viewing.
     */
    public int getPage(UUID playerUUID) {
        return playerPages.getOrDefault(playerUUID, 0);
    }

    /**
     * Removes a player from the page tracker.
     */
    public void removePlayer(UUID playerUUID) {
        playerPages.remove(playerUUID);
    }

    // -----------------------------------------------
    // GUI Building
    // -----------------------------------------------

    private void buildAndOpen(Player player, List<UUID> friends, int page) {
        int size = plugin.getConfig().getInt("gui.size", 54);
        size = roundToValidSize(size);

        int friendsPerPage = plugin.getConfig().getInt("gui.friends-per-page", 45);
        // Clamp to available data slots
        int dataSlots = size - 9; // bottom row reserved for navigation
        friendsPerPage = Math.min(friendsPerPage, dataSlots);

        int totalPages = friends.isEmpty() ? 1 : (int) Math.ceil((double) friends.size() / friendsPerPage);
        page = Math.max(0, Math.min(page, totalPages - 1));

        String rawTitle = plugin.getConfig().getString("gui.title", "&0&l✦ &r<gradient:#FF8C00:#FFD700>Friends</gradient>");
        String fullTitle = rawTitle + " &8(" + (page + 1) + "/" + totalPages + ")";
        String title = ChatUtil.colorize(fullTitle);

        Inventory inv = Bukkit.createInventory(new FriendsHolder(player.getUniqueId(), page, friends), size, title);

        // Fill border in bottom row
        fillBorder(inv, size);

        // Fill friend heads
        int start = page * friendsPerPage;
        int end   = Math.min(start + friendsPerPage, friends.size());

        for (int i = start; i < end; i++) {
            UUID friendUUID = friends.get(i);
            int slot = i - start;
            inv.setItem(slot, buildFriendHead(friendUUID));
        }

        // Navigation
        int prevSlot = plugin.getConfig().getInt("gui.prev-page-slot", 48);
        int infoSlot = plugin.getConfig().getInt("gui.info-slot", 49);
        int nextSlot = plugin.getConfig().getInt("gui.next-page-slot", 50);

        if (page > 0) {
            inv.setItem(prevSlot, new ItemBuilder(Material.ARROW)
                    .name("&a« Previous Page")
                    .lore("&7Page &f" + page + " &7of &f" + totalPages)
                    .build());
        }

        inv.setItem(infoSlot, new ItemBuilder(Material.NETHER_STAR)
                .name("&bFriend List")
                .lore(
                        "&7Page: &f" + (page + 1) + " &7/ &f" + totalPages,
                        "&7Friends: &f" + friends.size()
                )
                .build());

        if (page < totalPages - 1) {
            inv.setItem(nextSlot, new ItemBuilder(Material.ARROW)
                    .name("&aNext Page »")
                    .lore("&7Page &f" + (page + 2) + " &7of &f" + totalPages)
                    .build());
        }

        player.openInventory(inv);
    }

    private ItemStack buildFriendHead(UUID friendUUID) {
        String name = plugin.getFriendManager().getPlayerName(friendUUID);
        boolean online = Bukkit.getPlayer(friendUUID) != null;

        String statusKey = online ? "messages.gui-lore-online" : "messages.gui-lore-offline";
        String status = plugin.getConfig().getString(statusKey, online ? "&aOnline" : "&7Offline");

        List<String> lore = Arrays.asList(
                status,
                "",
                plugin.getConfig().getString("messages.gui-lore-left-click",   "&7Left Click &8» &fMessage"),
                plugin.getConfig().getString("messages.gui-lore-right-click",  "&7Right Click &8» &fTeleport Request"),
                plugin.getConfig().getString("messages.gui-lore-shift-click",  "&7Shift Click &8» &fRemove Friend"),
                plugin.getConfig().getString("messages.gui-lore-middle-click", "&7Middle Click &8» &fParty Invite")
        );

        return new ItemBuilder(SkullUtil.createSkull(name, friendUUID))
                .name((online ? "&a" : "&7") + name)
                .lore(lore.toArray(new String[0]))
                .build();
    }

    private void fillBorder(Inventory inv, int size) {
        String mat = plugin.getConfig().getString("gui.border-material", "BLACK_STAINED_GLASS_PANE");
        String borderName = ChatUtil.colorize(plugin.getConfig().getString("gui.border-name", " "));
        Material material;
        try {
            material = Material.valueOf(mat);
        } catch (IllegalArgumentException e) {
            material = Material.BLACK_STAINED_GLASS_PANE;
        }

        // Fill bottom navigation row
        ItemStack border = new ItemBuilder(material).name(borderName).build();
        int bottomStart = size - 9;
        for (int i = bottomStart; i < size; i++) {
            inv.setItem(i, border);
        }
    }

    /**
     * Sorts friends: online first, then alphabetically.
     */
    private List<UUID> sortFriends(List<UUID> uuids) {
        uuids.sort(Comparator
                .comparing((UUID uuid) -> Bukkit.getPlayer(uuid) == null) // false (online) comes first
                .thenComparing(uuid -> {
                    String n = plugin.getFriendManager().getPlayerName(uuid);
                    return n.toLowerCase();
                })
        );
        return uuids;
    }

    private int roundToValidSize(int size) {
        if (size <= 9)  return 9;
        if (size <= 18) return 18;
        if (size <= 27) return 27;
        if (size <= 36) return 36;
        if (size <= 45) return 45;
        return 54;
    }

    // -----------------------------------------------
    // Holder (identifies our GUI inventories)
    // -----------------------------------------------

    /**
     * InventoryHolder used to identify AdvancedFriends GUI inventories.
     */
    public static class FriendsHolder implements InventoryHolder {
        private final UUID viewerUUID;
        private final int page;
        private final List<UUID> friends;

        public FriendsHolder(UUID viewerUUID, int page, List<UUID> friends) {
            this.viewerUUID = viewerUUID;
            this.page       = page;
            this.friends    = friends;
        }

        public UUID getViewerUUID() { return viewerUUID; }
        public int getPage()        { return page; }
        public List<UUID> getFriends() { return friends; }

        @Override
        public Inventory getInventory() { return null; }
    }
}