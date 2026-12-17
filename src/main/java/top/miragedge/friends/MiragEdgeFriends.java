package top.miragedge.friends;

import top.miragedge.friends.api.FriendsAPI;
import top.miragedge.friends.gui.GuiNavigator;
import top.miragedge.friends.bedrock.BedrockMainMenu;
import top.miragedge.friends.gui.MainMenuGUI;
import top.miragedge.friends.listeners.PartyChatListener;
import top.miragedge.friends.party.PartyManager;
import top.miragedge.friends.utils.UpdateChecker;
import top.miragedge.friends.commands.FriendCommand;
import top.miragedge.friends.commands.FriendMessageCommand;
import top.miragedge.friends.listeners.InventoryClickListener;
import top.miragedge.friends.listeners.PlayerJoinListener;
import top.miragedge.friends.managers.*;
import top.miragedge.friends.placeholders.FriendsExpansion;
import top.miragedge.friends.storage.Database;
import top.miragedge.friends.storage.MySQL;
import top.miragedge.friends.storage.SQLite;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.UUID;
import java.util.logging.Level;

/**
 * MiragEdgeFriends - A modern friends system for Spigot/Paper servers.
 *
 * @author execute
 * @version 1.0.0
 */
public final class MiragEdgeFriends extends JavaPlugin {

    private static MiragEdgeFriends instance;

    // Managers
    private Database database;
    private FriendManager friendManager;
    private RequestManager requestManager;
    private GUIManager guiManager;
    private SettingsManager settingsManager;
    private IntimacyManager intimacyManager;
    private BirthdayManager birthdayManager;
    private BlacklistManager blacklistManager;
    private FriendGroupManager friendGroupManager;
    private GuiNavigator guiNavigator;
    private FriendsAPI api;
    private PartyManager partyManager;
    private UpdateChecker updateChecker;
    private OfflineMessageManager offlineMessageManager;
    private SummonManager summonManager;

    @Override
    public void onEnable() {
        instance = this;

        // Save default configs
        saveDefaultConfig();
        migrateConfig();

        // Initialize storage
        if (!initDatabase()) {
            getLogger().severe("Failed to initialize database. Disabling plugin.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        // Initialize managers
        settingsManager    = new SettingsManager(this);
        partyManager       = new PartyManager(this);
        friendManager      = new FriendManager(this, database);
        requestManager     = new RequestManager(this);
        guiManager         = new GUIManager(this);
        intimacyManager    = new IntimacyManager(this, database);
        birthdayManager    = new BirthdayManager(this, database);
        blacklistManager   = new BlacklistManager(this, database);
        friendGroupManager = new FriendGroupManager(this, database);
        guiNavigator       = new GuiNavigator();
        api                = new FriendsAPI(friendManager, settingsManager);
        offlineMessageManager = new OfflineMessageManager(this, database);
        summonManager      = new SummonManager(this);

        // Register commands
        registerCommands();

        // Register listeners
        registerListeners();

        // PlaceholderAPI hook
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            new FriendsExpansion(this, friendManager, intimacyManager, birthdayManager,
                    blacklistManager, friendGroupManager).register();
            getLogger().info("Hooked into PlaceholderAPI.");
        }

        // Update checker
        if (getConfig().getBoolean("update-checker.enabled", true)) {
            int resourceId = getConfig().getInt("update-checker.resource-id", 0);
            if (resourceId > 0) {
                updateChecker = new UpdateChecker(this, resourceId);
                Bukkit.getPluginManager().registerEvents(updateChecker, this);
                updateChecker.check(latest -> {
                    if (updateChecker.isOutdated(latest)) {
                        getLogger().warning("A new update is available: v" + latest
                                + " (you have v" + getDescription().getVersion() + ")");
                        getLogger().warning("Download: https://spigotmc.org/resources/" + resourceId);
                    } else {
                        getLogger().info("Plugin is up to date.");
                    }
                });
            }
        }

        getLogger().info("MiragEdgeFriends v" + getDescription().getVersion() + " enabled successfully.");
    }

    /**
     * Migrates outdated config values to current defaults.
     * Called on every startup so old installs get updated keys.
     */
    private void migrateConfig() {
        boolean dirty = false;

        // Update prefix if it's the old default (no gradient)
        String prefix = getConfig().getString("messages.prefix", "");
        if (prefix.isEmpty() || prefix.equals("&8[&bFriends&8]")) {
            getConfig().set("messages.prefix", "<gradient:#FF8C00:#FFD700>好友 >></gradient>");
            dirty = true;
        }

        String partyPrefix = getConfig().getString("messages.party-prefix", "");
        if (partyPrefix.isEmpty()) {
            getConfig().set("messages.party-prefix", "<gradient:#FF8C00:#FFD700>队伍 >></gradient>");
            dirty = true;
        }

        if (dirty) {
            saveConfig();
            getLogger().info("Config migrated to latest defaults.");
        }
    }

    @Override
    public void onDisable() {
        // Cancel all pending teleport tasks
        if (requestManager != null) {
            requestManager.cancelAll();
        }

        // Cancel summon requests
        if (summonManager != null) {
            summonManager.cancelAll();
        }

        // Cancel party invite tasks
        if (partyManager != null) {
            partyManager.cancelAll();
        }

        // Close database connection
        if (database != null) {
            database.close();
        }

        getLogger().info("MiragEdgeFriends disabled.");
    }

    /**
     * Initializes the database connection and schema.
     * Supports both SQLite and MySQL based on config.yml.
     *
     * @return true if successful, false otherwise
     */
    private boolean initDatabase() {
        String type = getConfig().getString("database.type", "sqlite");
        try {
            if ("mysql".equalsIgnoreCase(type)) {
                database = new MySQL(this);
            } else {
                database = new SQLite(this);
            }
            database.initialize();
            return true;
        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "Could not initialize database (" + type + ")!", e);
            return false;
        }
    }

    private void registerCommands() {
        FriendCommand friendCmd = new FriendCommand(this);
        getCommand("friend").setExecutor(friendCmd);
        getCommand("friend").setTabCompleter(friendCmd);

        FriendMessageCommand fmsgCmd = new FriendMessageCommand(this);
        getCommand("fmsg").setExecutor(fmsgCmd);
        getCommand("fmsg").setTabCompleter(fmsgCmd);
    }

    private void registerListeners() {
        Bukkit.getPluginManager().registerEvents(new PlayerJoinListener(this), this);
        Bukkit.getPluginManager().registerEvents(new InventoryClickListener(this), this);
        Bukkit.getPluginManager().registerEvents(new PartyChatListener(this), this);
    }

    /**
     * Reloads the plugin configuration and settings.
     */
    public void reload() {
        reloadConfig();
        settingsManager.reload();
        getLogger().info("MiragEdgeFriends configuration reloaded.");
    }

    // -----------------------------------------------
    // Static accessor
    // -----------------------------------------------

    public static MiragEdgeFriends getInstance() {
        return instance;
    }

    // -----------------------------------------------
    // Getters
    // -----------------------------------------------

    public Database getDatabase() {
        return database;
    }

    public FriendManager getFriendManager() {
        return friendManager;
    }

    public RequestManager getRequestManager() {
        return requestManager;
    }

    public GUIManager getGuiManager() {
        return guiManager;
    }

    public SettingsManager getSettingsManager() {
        return settingsManager;
    }

    public IntimacyManager getIntimacyManager() {
        return intimacyManager;
    }

    public BirthdayManager getBirthdayManager() {
        return birthdayManager;
    }

    public BlacklistManager getBlacklistManager() {
        return blacklistManager;
    }

    public FriendGroupManager getFriendGroupManager() {
        return friendGroupManager;
    }

    public GuiNavigator getGuiNavigator() {
        return guiNavigator;
    }

    public FriendsAPI getAPI() {
        return api;
    }

    public UpdateChecker getUpdateChecker() {
        return updateChecker;
    }

    public PartyManager getPartyManager() {
        return partyManager;
    }

    public OfflineMessageManager getOfflineMessageManager() {
        return offlineMessageManager;
    }

    public SummonManager getSummonManager() {
        return summonManager;
    }

    // -----------------------------------------------
    // Static entry for external integration
    // -----------------------------------------------

    /**
     * Opens the main friends GUI for the given player.
     * <p>
     * This is the entry point for external integrations (e.g. MiragEdgeMenu).
     * It automatically detects Bedrock (Geyser) players and will open the
     * Bedrock form system if FloodgateApi is available; otherwise opens the
     * standard JE chest GUI.
     *
     * @param player the player to open the GUI for
     */
    public static void openMain(Player player) {
        MiragEdgeFriends plugin = getInstance();
        if (plugin == null) return;

        // Check for Bedrock player via FloodgateApi
        if (Bukkit.getPluginManager().isPluginEnabled("floodgate")) {
            try {
                Class<?> floodgateApiClass = Class.forName("org.geysermc.floodgate.api.FloodgateApi");
                Object floodgateApi = floodgateApiClass.getMethod("getInstance").invoke(null);
                boolean isBedrock = (boolean) floodgateApiClass.getMethod("isFloodgatePlayer", UUID.class)
                        .invoke(floodgateApi, player.getUniqueId());
                if (isBedrock) {
                    BedrockMainMenu.open(player, plugin);
                    return;
                }
            } catch (Exception ignored) {
                // Floodgate not available or incompatible — fall through to JE GUI
            }
        }

        // JE GUI
        MainMenuGUI.open(player, plugin);
    }
}