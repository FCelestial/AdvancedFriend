package top.miragedge.friends.managers;

import top.miragedge.friends.MiragEdgeFriends;
import top.miragedge.friends.utils.ChatUtil;
import top.miragedge.friends.utils.ItemBuilder;
import top.miragedge.friends.utils.SkullUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/**
 * Builds paginated friend GUI inventories with group filtering, intimacy display,
 * and birthday markers.
 *
 * Layout (54-slot):
 *   Slot  0-8  → group filter bar (全选/朋友/基友/家人…) — decorative border when the
 *                player has no custom groups
 *   Slots 9-44 → friend heads (up to 36 per page when filter bar shown, else 45 from slot 0)
 *   Slot  45-47, 51-53 → decorative border items
 *   Slot  48 → Previous page
 *   Slot  49 → Info / page indicator
 *   Slot  50 → Next page
 */
public class GUIManager {

    /** Sentinel group name meaning "show all friends". */
    public static final String GROUP_ALL = "全选";

    private final MiragEdgeFriends plugin;

    /** Tracks which page each player is viewing. */
    private final Map<UUID, Integer> playerPages = new HashMap<>();

    /** Tracks the currently selected group filter per player. */
    private final Map<UUID, String> playerGroups = new HashMap<>();

    public GUIManager(MiragEdgeFriends plugin) {
        this.plugin = plugin;
    }

    // -----------------------------------------------
    // Public API
    // -----------------------------------------------

    /** Opens the friends GUI for the given player, loading friend data async. */
    public void openGUI(Player player) {
        openGUI(player, 0, GROUP_ALL);
    }

    /** Opens the friends GUI at a specific page, keeping the current group filter. */
    public void openGUI(Player player, int page) {
        openGUI(player, page, playerGroups.getOrDefault(player.getUniqueId(), GROUP_ALL));
    }

    /** Opens the friends GUI at a specific page with the given group filter. */
    public void openGUI(Player player, int page, String groupFilter) {
        playerPages.put(player.getUniqueId(), page);
        playerGroups.put(player.getUniqueId(), groupFilter);

        ChatUtil.playSound(player, plugin.getConfig().getString("sounds.gui-open", "ITEM_BOOK_PAGE_TURN"));

        UUID viewerUUID = player.getUniqueId();

        // Phase 1: Fetch friends + group names concurrently
        CompletableFuture<Set<UUID>> friendsFuture =
                plugin.getFriendManager().getFriends(viewerUUID);
        CompletableFuture<List<String>> groupsFuture =
                plugin.getFriendGroupManager().getGroups(viewerUUID);

        friendsFuture.thenCombine(groupsFuture, (friendSet, groupNames) -> {
            boolean showFilterBar = groupNames != null && !groupNames.isEmpty();
            List<UUID> friends = new ArrayList<>(friendSet);
            String effectiveGroup = (showFilterBar && groupFilter != null && !GROUP_ALL.equals(groupFilter))
                    ? groupFilter : GROUP_ALL;

            // Phase 2: Build group member counts map
            Map<String, Integer> groupCounts = new LinkedHashMap<>();
            for (String g : groupNames) {
                groupCounts.put(g, 0); // placeholder, will be filled in async
            }

            List<CompletableFuture<Void>> countFutures = new ArrayList<>();
            for (String g : groupNames) {
                countFutures.add(
                    plugin.getFriendGroupManager().getGroupMembers(viewerUUID, g)
                        .thenAccept(members -> groupCounts.put(g, members.size()))
                );
            }

            CompletableFuture<Void> allCounts = countFutures.isEmpty()
                    ? CompletableFuture.completedFuture(null)
                    : CompletableFuture.allOf(countFutures.toArray(new CompletableFuture[0]));

            // Phase 3: Filter by group (if needed)
            CompletableFuture<List<UUID>> filteredFuture;
            if (GROUP_ALL.equals(effectiveGroup)) {
                filteredFuture = CompletableFuture.completedFuture(friends);
            } else {
                filteredFuture = filterByGroup(friends, viewerUUID, effectiveGroup);
            }

            // Phase 4: Collect data, sort, build
            allCounts.thenCombine(filteredFuture, (v, filtered) -> {
                collectSortDataAndBuild(player, filtered, viewerUUID, groupNames, groupCounts,
                        showFilterBar, effectiveGroup, page);
                return null;
            });
            return null;
        }).exceptionally(ex -> {
            plugin.getLogger().warning("Failed to open friend GUI for " + player.getName() + ": " + ex.getMessage());
            return null;
        });
    }

    /** Returns the page a player is currently viewing. */
    public int getPage(UUID playerUUID) {
        return playerPages.getOrDefault(playerUUID, 0);
    }

    /** Returns the group filter a player is currently viewing (default {@link #GROUP_ALL}). */
    public String getGroupFilter(UUID playerUUID) {
        return playerGroups.getOrDefault(playerUUID, GROUP_ALL);
    }

    /** Removes a player from all trackers. */
    public void removePlayer(UUID playerUUID) {
        playerPages.remove(playerUUID);
        playerGroups.remove(playerUUID);
    }

    // -----------------------------------------------
    // Async data collection & sorting
    // -----------------------------------------------

    /**
     * Fetches intimacy levels and birthday status for every friend, sorts them,
     * then builds and opens the GUI on the main thread.
     */
    private void collectSortDataAndBuild(Player player, List<UUID> friends, UUID viewerUUID,
                                         List<String> groupNames, Map<String, Integer> groupCounts,
                                         boolean showFilterBar, String groupFilter, int page) {
        if (friends.isEmpty()) {
            Bukkit.getScheduler().runTask(plugin, () ->
                    buildAndOpen(player, friends, Collections.emptyMap(), page,
                            groupNames, groupCounts, showFilterBar, groupFilter));
            return;
        }

        // Fetch intimacy value + birthday status for each friend
        List<CompletableFuture<FriendSortKey>> futures = new ArrayList<>();
        for (UUID friendUUID : friends) {
            // getIntimacy returns raw intimacy value, then map to level
            CompletableFuture<Integer> intimacyFuture =
                    plugin.getIntimacyManager().getIntimacy(viewerUUID, friendUUID);
            CompletableFuture<Boolean> birthdayFuture =
                    plugin.getBirthdayManager().isBirthdayToday(friendUUID);
            futures.add(intimacyFuture.thenCombine(birthdayFuture, (rawIntimacy, isBirthday) -> {
                int level = plugin.getIntimacyManager().getIntimacyLevel(rawIntimacy);
                return new FriendSortKey(friendUUID, level, isBirthday);
            }));
        }

        CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).thenAccept(v -> {
            List<FriendSortKey> keys = futures.stream()
                    .map(CompletableFuture::join)
                    .collect(Collectors.toList());

            // Sort: online first → birthday first → intimacy desc → name asc
            keys.sort((a, b) -> {
                int online = Boolean.compare(
                        Bukkit.getPlayer(b.uuid) == null,
                        Bukkit.getPlayer(a.uuid) == null);
                if (online != 0) return online;

                int bday = Boolean.compare(b.isBirthday, a.isBirthday);
                if (bday != 0) return bday;

                int intimacy = Integer.compare(b.intimacy, a.intimacy);
                if (intimacy != 0) return intimacy;

                return plugin.getFriendManager().getPlayerName(a.uuid)
                        .toLowerCase()
                        .compareTo(plugin.getFriendManager().getPlayerName(b.uuid).toLowerCase());
            });

            // Build a map for quick lookup of intimacy level + birthday status
            Map<UUID, FriendSortKey> sortDataMap = new HashMap<>();
            for (FriendSortKey k : keys) {
                sortDataMap.put(k.uuid, k);
            }

            List<UUID> sorted = keys.stream().map(k -> k.uuid).collect(Collectors.toList());

            Player p = Bukkit.getPlayer(viewerUUID);
            if (p != null && p.isOnline()) {
                Bukkit.getScheduler().runTask(plugin, () ->
                        buildAndOpen(p, sorted, sortDataMap, page,
                                groupNames, groupCounts, showFilterBar, groupFilter));
            }
        });
    }

    /**
     * Filters a list of friends by a specific group name.
     * Runs within the async chain so .join() is safe.
     */
    private CompletableFuture<List<UUID>> filterByGroup(List<UUID> friends, UUID viewerUUID, String groupName) {
        List<CompletableFuture<UUID>> futures = new ArrayList<>();
        for (UUID f : friends) {
            futures.add(plugin.getFriendGroupManager().getFriendGroup(viewerUUID, f)
                    .thenApply(g -> groupName.equals(g) ? f : null));
        }
        return CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]))
                .thenApply(v -> futures.stream()
                        .map(CompletableFuture::join)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toList()));
    }

    // -----------------------------------------------
    // GUI Building
    // -----------------------------------------------

    private void buildAndOpen(Player player, List<UUID> friends,
                              Map<UUID, FriendSortKey> sortData, int page,
                              List<String> groupNames, Map<String, Integer> groupCounts,
                              boolean showFilterBar, String groupFilter) {
        int size = plugin.getConfig().getInt("gui.size", 54);
        size = roundToValidSize(size);

        int friendsPerPage = plugin.getConfig().getInt("gui.friends-per-page", 45);
        // Bottom row reserved for navigation, top row optionally for filter bar
        int dataSlots = size - 9;
        if (showFilterBar) dataSlots -= 9;
        friendsPerPage = Math.min(friendsPerPage, dataSlots);

        int totalPages = friends.isEmpty() ? 1 : (int) Math.ceil((double) friends.size() / friendsPerPage);
        page = Math.max(0, Math.min(page, totalPages - 1));

        String rawTitle = plugin.getConfig().getString("gui.title", "&0&l✦ &r<gradient:#FF8C00:#FFD700>Friends</gradient>");
        String fullTitle = rawTitle + " &8(" + (page + 1) + "/" + totalPages + ")";
        String title = ChatUtil.colorize(fullTitle);

        Inventory inv = Bukkit.createInventory(
                new FriendsHolder(player.getUniqueId(), page, friends, groupFilter, groupNames, groupCounts),
                size, title);

        // Top group filter bar (or decorative border if no custom groups)
        if (showFilterBar) {
            fillGroupFilterBar(inv, groupNames, groupCounts, groupFilter);
        } else {
            fillTopBorder(inv);
        }

        // Fill friend heads
        int dataStart = showFilterBar ? 9 : 0;
        int start = page * friendsPerPage;
        int end   = Math.min(start + friendsPerPage, friends.size());

        for (int i = start; i < end; i++) {
            UUID friendUUID = friends.get(i);
            int slot = dataStart + (i - start);
            FriendSortKey data = sortData.get(friendUUID);
            int intimacyLevel = data != null ? data.intimacy : 0;
            boolean isBirthday = data != null && data.isBirthday;
            inv.setItem(slot, buildFriendHead(player.getUniqueId(), friendUUID, intimacyLevel, isBirthday));
        }

        // Bottom navigation row
        fillBorder(inv, size);

        int prevSlot = plugin.getConfig().getInt("gui.prev-page-slot", 48);
        int infoSlot = plugin.getConfig().getInt("gui.info-slot", 49);
        int nextSlot = plugin.getConfig().getInt("gui.next-page-slot", 50);

        if (page > 0) {
            inv.setItem(prevSlot, new ItemBuilder(Material.ARROW)
                    .name("&a« 上一页")
                    .lore("&7第 &f" + page + " &7页 / 共 &f" + totalPages + " &7页")
                    .build());
        }

        inv.setItem(infoSlot, new ItemBuilder(Material.NETHER_STAR)
                .name("&b好友列表")
                .lore(
                        "&7第 &f" + (page + 1) + " &7页 / 共 &f" + totalPages + " &7页",
                        "&7好友数量: &f" + friends.size()
                )
                .build());

        if (page < totalPages - 1) {
            inv.setItem(nextSlot, new ItemBuilder(Material.ARROW)
                    .name("&a下一页 »")
                    .lore("&7第 &f" + (page + 2) + " &7页 / 共 &f" + totalPages + " &7页")
                    .build());
        }

        player.openInventory(inv);
    }

    /**
     * Fills the top 9-slot group filter bar. Slot 0 is always 全选 (show all),
     * followed by each of the player's groups. Selected group uses a cyan pane,
     * unselected ones use a gray pane.
     */
    private void fillGroupFilterBar(Inventory inv, List<String> groupNames,
                                    Map<String, Integer> groupCounts, String currentGroup) {
        if (inv.getSize() < 9) return;

        // Slot 0: 全选
        boolean allSelected = GROUP_ALL.equals(currentGroup);
        inv.setItem(0, buildFilterItem(GROUP_ALL, "显示全部好友", groupCounts, allSelected));

        // Slots 1-8: player's groups
        int slot = 1;
        for (String groupName : groupNames) {
            if (slot >= 9) break;
            inv.setItem(slot, buildFilterItem(groupName,
                    "分组: " + groupName,
                    groupCounts, groupName.equals(currentGroup)));
            slot++;
        }

        // Fill remaining top slots with decorative panes
        ItemStack filler = new ItemBuilder(Material.BLACK_STAINED_GLASS_PANE)
                .name(" ")
                .build();
        for (int i = slot; i < 9; i++) {
            inv.setItem(i, filler);
        }
    }

    private ItemStack buildFilterItem(String groupName, String title,
                                      Map<String, Integer> groupCounts, boolean selected) {
        Material mat = selected ? Material.CYAN_STAINED_GLASS_PANE : Material.GRAY_STAINED_GLASS_PANE;
        int count = groupCounts.getOrDefault(groupName, 0);
        return new ItemBuilder(mat)
                .name((selected ? "&b» &f" : "&7") + groupName)
                .lore(
                        title,
                        selected ? "&7当前筛选: &b" + groupName : "&7点击切换到此分组",
                        "&7好友数: &f" + count
                )
                .build();
    }

    private ItemStack buildFriendHead(UUID viewerUUID, UUID friendUUID,
                                      int intimacyLevel, boolean isBirthday) {
        String name = plugin.getFriendManager().getPlayerName(friendUUID);
        boolean online = Bukkit.getPlayer(friendUUID) != null;

        String statusKey = online ? "messages.gui-lore-online" : "messages.gui-lore-offline";
        String status = plugin.getConfig().getString(statusKey, online ? "&a在线" : "&7离线");

        List<String> lore = new ArrayList<>();
        lore.add(status);

        // Intimacy level line
        String intimacyLine = plugin.getConfig().getString(
                "messages.gui-lore-intimacy", "&e亲密: &f%level%");
        String levelName = plugin.getIntimacyManager().getIntimacyLevelName(intimacyLevel);
        lore.add(intimacyLine.replace("%level%", levelName));

        // Birthday marker
        if (isBirthday) {
            lore.add(plugin.getConfig().getString("messages.gui-lore-birthday", "&d★ 今天生日！"));
        }

        lore.add("");
        lore.add(plugin.getConfig().getString("messages.gui-lore-left-click",   "&7左键点击 &8» &f发送消息"));
        lore.add(plugin.getConfig().getString("messages.gui-lore-right-click",  "&7右键点击 &8» &f使用 /tpa 传送"));
        lore.add(plugin.getConfig().getString("messages.gui-lore-shift-click",  "&7Shift点击 &8» &f删除好友"));
        lore.add(plugin.getConfig().getString("messages.gui-lore-middle-click", "&7中键点击 &8» &f队伍邀请"));

        return new ItemBuilder(SkullUtil.createSkull(name, friendUUID))
                .name((online ? "&a" : "&7") + name)
                .lore(lore)
                .build();
    }

    private void fillTopBorder(Inventory inv) {
        String mat = plugin.getConfig().getString("gui.border-material", "BLACK_STAINED_GLASS_PANE");
        String borderName = ChatUtil.colorize(plugin.getConfig().getString("gui.border-name", " "));
        Material material;
        try {
            material = Material.valueOf(mat);
        } catch (IllegalArgumentException e) {
            material = Material.BLACK_STAINED_GLASS_PANE;
        }
        ItemStack border = new ItemBuilder(material).name(borderName).build();
        for (int i = 0; i < 9; i++) {
            inv.setItem(i, border);
        }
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

        ItemStack border = new ItemBuilder(material).name(borderName).build();
        int bottomStart = size - 9;
        for (int i = bottomStart; i < size; i++) {
            inv.setItem(i, border);
        }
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
    // Sort key helper
    // -----------------------------------------------

    /** Aggregated sort data for a single friend. */
    private static class FriendSortKey {
        final UUID uuid;
        final int intimacy;
        final boolean isBirthday;

        FriendSortKey(UUID uuid, int intimacy, boolean isBirthday) {
            this.uuid = uuid;
            this.intimacy = intimacy;
            this.isBirthday = isBirthday;
        }
    }

    // -----------------------------------------------
    // Holder (identifies our GUI inventories)
    // -----------------------------------------------

    /**
     * InventoryHolder used to identify MiragEdgeFriends GUI inventories.
     * Tracks the viewer, page, friends, current group filter and available groups.
     */
    public static class FriendsHolder implements InventoryHolder {
        private final UUID viewerUUID;
        private final int page;
        private final List<UUID> friends;
        private final String currentGroup;
        private final List<String> groupNames;
        private final Map<String, Integer> groupCounts;

        public FriendsHolder(UUID viewerUUID, int page, List<UUID> friends,
                             String currentGroup, List<String> groupNames,
                             Map<String, Integer> groupCounts) {
            this.viewerUUID   = viewerUUID;
            this.page         = page;
            this.friends      = friends;
            this.currentGroup = currentGroup;
            this.groupNames   = groupNames;
            this.groupCounts  = groupCounts;
        }

        public UUID getViewerUUID()      { return viewerUUID; }
        public int getPage()             { return page; }
        public List<UUID> getFriends()   { return friends; }
        public String getCurrentGroup()  { return currentGroup; }
        public List<String> getGroupNames() { return groupNames; }
        public Map<String, Integer> getGroupCounts() { return groupCounts; }

        @Override
        public Inventory getInventory() { return null; }
    }
}