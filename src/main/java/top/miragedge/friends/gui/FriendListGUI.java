package top.miragedge.friends.gui;

import top.miragedge.friends.MiragEdgeFriends;
import top.miragedge.friends.utils.ChatUtil;
import top.miragedge.friends.utils.ItemBuilder;
import top.miragedge.friends.utils.SkullUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/**
 * Paginated friend list GUI with group filtering, intimacy display,
 * birthday markers, and a back button to the main menu.
 *
 * <p>Layout (54-slot):
 *   <ul>
 *     <li>Slots 0-8  → group filter bar or decorative border</li>
 *     <li>Slots 9-44 → friend heads (up to 36 per page)</li>
 *     <li>Slot  45   → return to main menu (ARROW)</li>
 *     <li>Slots 48   → Previous page</li>
 *     <li>Slots 49   → Info / page indicator</li>
 *     <li>Slots 50   → Next page</li>
 *   </ul>
 */
public final class FriendListGUI {

    private FriendListGUI() {}

    /** Sentinel group name meaning "show all friends". */
    public static final String GROUP_ALL = "全选";

    /**
     * Opens the friend list GUI for the given player.
     *
     * @param player the player
     * @param plugin the plugin instance
     * @param page   the page number (0-based)
     */
    public static void open(Player player, MiragEdgeFriends plugin, int page) {
        open(player, plugin, page, GROUP_ALL);
    }

    /**
     * Opens the friend list GUI with a specific group filter.
     *
     * @param player       the player
     * @param plugin       the plugin instance
     * @param page         the page number (0-based)
     * @param groupFilter  the group name filter, or {@link #GROUP_ALL}
     */
    public static void open(Player player, MiragEdgeFriends plugin, int page, String groupFilter) {
        UUID viewerUUID = player.getUniqueId();

        ChatUtil.playSound(player, plugin.getConfig().getString("sounds.gui-open", "ITEM_BOOK_PAGE_TURN"));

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
                groupCounts.put(g, 0);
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

            // Phase 3: Filter by group
            CompletableFuture<List<UUID>> filteredFuture;
            if (GROUP_ALL.equals(effectiveGroup)) {
                filteredFuture = CompletableFuture.completedFuture(friends);
            } else {
                filteredFuture = filterByGroup(friends, viewerUUID, effectiveGroup, plugin);
            }

            // Phase 4: collect data, sort, build
            allCounts.thenCombine(filteredFuture, (v, filtered) -> {
                collectSortDataAndBuild(player, filtered, viewerUUID, groupNames, groupCounts,
                        showFilterBar, effectiveGroup, page, plugin);
                return null;
            });
            return null;
        }).exceptionally(ex -> {
            plugin.getLogger().warning("Failed to open friend list GUI for " + player.getName() + ": " + ex.getMessage());
            return null;
        });
    }

    // -----------------------------------------------
    // Async data collection & sorting
    // -----------------------------------------------

    private static void collectSortDataAndBuild(Player player, List<UUID> friends, UUID viewerUUID,
                                                List<String> groupNames, Map<String, Integer> groupCounts,
                                                boolean showFilterBar, String groupFilter, int page,
                                                MiragEdgeFriends plugin) {
        if (friends.isEmpty()) {
            Bukkit.getScheduler().runTask(plugin, () ->
                    buildAndOpen(player, friends, Collections.emptyMap(), page,
                            groupNames, groupCounts, showFilterBar, groupFilter, plugin));
            return;
        }

        List<CompletableFuture<FriendSortKey>> futures = new ArrayList<>();
        for (UUID friendUUID : friends) {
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

            Map<UUID, FriendSortKey> sortDataMap = new HashMap<>();
            for (FriendSortKey k : keys) {
                sortDataMap.put(k.uuid, k);
            }

            List<UUID> sorted = keys.stream().map(k -> k.uuid).collect(Collectors.toList());

            Player p = Bukkit.getPlayer(viewerUUID);
            if (p != null && p.isOnline()) {
                Bukkit.getScheduler().runTask(plugin, () ->
                        buildAndOpen(p, sorted, sortDataMap, page,
                                groupNames, groupCounts, showFilterBar, groupFilter, plugin));
            }
        });
    }

    private static CompletableFuture<List<UUID>> filterByGroup(List<UUID> friends, UUID viewerUUID,
                                                                 String groupName, MiragEdgeFriends plugin) {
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

    private static void buildAndOpen(Player player, List<UUID> friends,
                                     Map<UUID, FriendSortKey> sortData, int page,
                                     List<String> groupNames, Map<String, Integer> groupCounts,
                                     boolean showFilterBar, String groupFilter,
                                     MiragEdgeFriends plugin) {
        int size = plugin.getConfig().getInt("gui.size", 54);
        size = roundToValidSize(size);

        int friendsPerPage = plugin.getConfig().getInt("gui.friends-per-page", 45);
        // Data area is always slots 9..(size-10): top row (9) + bottom row (9) excluded
        int dataSlots = size - 18;
        friendsPerPage = Math.min(friendsPerPage, dataSlots);

        int totalPages = friends.isEmpty() ? 1 : (int) Math.ceil((double) friends.size() / friendsPerPage);
        page = Math.max(0, Math.min(page, totalPages - 1));

        String rawTitle = plugin.getConfig().getString("gui.title", "&0&l✦ &r<gradient:#FF8C00:#FFD700>Friends</gradient>");
        String fullTitle = rawTitle + " &8(" + (page + 1) + "/" + totalPages + ")";
        String title = ChatUtil.colorize(fullTitle);

        Inventory inv = Bukkit.createInventory(
                new FriendListHolder(player.getUniqueId(), page, friends, groupFilter, groupNames, groupCounts),
                size, title);

        // Top group filter bar or decorative border
        // Note: data area ALWAYS starts at slot 9 so friend heads are never placed
        // under the top row, keeping click handling consistent regardless of groups.
        if (showFilterBar) {
            fillGroupFilterBar(inv, groupNames, groupCounts, groupFilter, plugin);
        } else {
            fillTopBorder(inv, plugin);
        }

        // Fill friend heads — data area always starts at slot 9
        final int dataStart = 9;
        int start = page * friendsPerPage;
        int end   = Math.min(start + friendsPerPage, friends.size());

        for (int i = start; i < end; i++) {
            UUID friendUUID = friends.get(i);
            int slot = dataStart + (i - start);
            FriendSortKey data = sortData.get(friendUUID);
            int intimacyLevel = data != null ? data.intimacy : 0;
            boolean isBirthday = data != null && data.isBirthday;
            inv.setItem(slot, buildFriendHead(player.getUniqueId(), friendUUID, intimacyLevel, isBirthday, plugin));
        }

        // Bottom row
        fillBottomBorder(inv, size, plugin);

        // Back button
        inv.setItem(45, new ItemBuilder(Material.ARROW)
                .name("&f返回主菜单")
                .lore("&7点击返回好友主菜单")
                .build());

        int prevSlot = plugin.getConfig().getInt("gui.prev-page-slot", 48);
        int infoSlot = plugin.getConfig().getInt("gui.info-slot", 49);
        int nextSlot = plugin.getConfig().getInt("gui.next-page-slot", 50);

        if (page > 0) {
            inv.setItem(prevSlot, new ItemBuilder(Material.ARROW)
                    .name("&a« 上一页")
                    .lore("&7第 &f" + (page) + " &7页 / 共 &f" + totalPages + " &7页")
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

    // -----------------------------------------------
    // Group filter bar
    // -----------------------------------------------

    private static void fillGroupFilterBar(Inventory inv, List<String> groupNames,
                                           Map<String, Integer> groupCounts, String currentGroup,
                                           MiragEdgeFriends plugin) {
        if (inv.getSize() < 9) return;

        boolean allSelected = GROUP_ALL.equals(currentGroup);
        // 全选计数 = 所有分组好友数之和（未分组好友不计入分组，但计入总数）
        int totalInGroups = groupCounts.values().stream().mapToInt(Integer::intValue).sum();
        Map<String, Integer> effectiveCounts = new LinkedHashMap<>(groupCounts);
        effectiveCounts.put(GROUP_ALL, totalInGroups);
        inv.setItem(0, buildFilterItem(GROUP_ALL, "显示全部好友", effectiveCounts, allSelected));

        int slot = 1;
        for (String groupName : groupNames) {
            if (slot >= 9) break;
            inv.setItem(slot, buildFilterItem(groupName, "分组: " + groupName, groupCounts, groupName.equals(currentGroup)));
            slot++;
        }

        ItemStack filler = new ItemBuilder(Material.BLACK_STAINED_GLASS_PANE)
                .name(" ")
                .build();
        for (int i = slot; i < 9; i++) {
            inv.setItem(i, filler);
        }
    }

    private static ItemStack buildFilterItem(String groupName, String title,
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

    private static ItemStack buildFriendHead(UUID viewerUUID, UUID friendUUID,
                                             int intimacyLevel, boolean isBirthday,
                                             MiragEdgeFriends plugin) {
        String name = plugin.getFriendManager().getPlayerName(friendUUID);
        boolean online = Bukkit.getPlayer(friendUUID) != null;

        String statusKey = online ? "messages.gui-lore-online" : "messages.gui-lore-offline";
        String status = plugin.getConfig().getString(statusKey, online ? "&a在线" : "&7离线");

        List<String> lore = new ArrayList<>();
        lore.add(status);

        // 亲密度等级
        String levelName = plugin.getIntimacyManager().getIntimacyLevelName(intimacyLevel);
        lore.add("&e♥ 亲密度: &f" + levelName + " &7(Lv." + intimacyLevel + ")");

        // 生日标记
        if (isBirthday) {
            lore.add("&d★ 今天生日！");
        }

        lore.add("");
        lore.add("&7左键点击 &8» &f查看详情");

        // 在线玩家名字亮绿色，离线灰色
        ItemBuilder builder = new ItemBuilder(SkullUtil.createSkull(name, friendUUID))
                .name((online ? "&a" : "&7") + name)
                .lore(lore);

        // 生日玩家发金光
        if (isBirthday) {
            builder.glow();
        }

        return builder.build();
    }

    private static void fillTopBorder(Inventory inv, MiragEdgeFriends plugin) {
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

    private static void fillBottomBorder(Inventory inv, int size, MiragEdgeFriends plugin) {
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

    private static int roundToValidSize(int size) {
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
    // Holder for friend list GUI
    // -----------------------------------------------

    /**
     * InventoryHolder for the friend list GUI. Extends {@link FriendGUIHolder}
     * and carries additional data for pagination and group filtering.
     */
    public static class FriendListHolder extends FriendGUIHolder {
        private final int page;
        private final List<UUID> friends;
        private final String currentGroup;
        private final List<String> groupNames;
        private final Map<String, Integer> groupCounts;

        public FriendListHolder(UUID viewerUUID, int page, List<UUID> friends,
                                String currentGroup, List<String> groupNames,
                                Map<String, Integer> groupCounts) {
            super(GuiNavigator.PAGE_FRIEND_LIST, viewerUUID);
            this.page = page;
            this.friends = friends;
            this.currentGroup = currentGroup;
            this.groupNames = groupNames;
            this.groupCounts = groupCounts;
        }

        public int getPage() { return page; }
        public List<UUID> getFriends() { return friends; }
        public String getCurrentGroup() { return currentGroup; }
        public List<String> getGroupNames() { return groupNames; }
        public Map<String, Integer> getGroupCounts() { return groupCounts; }
    }
}