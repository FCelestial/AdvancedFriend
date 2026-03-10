package me.execute.advancedfriends;

import me.execute.advancedfriends.api.FriendsAPI;
import me.execute.advancedfriends.listeners.PartyChatListener;
import me.execute.advancedfriends.party.PartyManager;
import me.execute.advancedfriends.utils.UpdateChecker;
import me.execute.advancedfriends.commands.FriendCommand;
import me.execute.advancedfriends.commands.FriendMessageCommand;
import me.execute.advancedfriends.listeners.InventoryClickListener;
import me.execute.advancedfriends.listeners.PlayerJoinListener;
import me.execute.advancedfriends.managers.*;
import me.execute.advancedfriends.placeholders.FriendsExpansion;
import me.execute.advancedfriends.storage.Database;
import me.execute.advancedfriends.storage.SQLite;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.logging.Level;

/**
 * AdvancedFriends - A modern friends system for Spigot/Paper servers.
 *
 * @author execute
 * @version 1.0.0
 */
public final class AdvancedFriends extends JavaPlugin {

    private static AdvancedFriends instance;

    // Managers
    private Database database;
    private FriendManager friendManager;
    private RequestManager requestManager;
    private GUIManager guiManager;
    private SettingsManager settingsManager;
    private FriendsAPI api;
    private PartyManager partyManager;
    private UpdateChecker updateChecker;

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
        settingsManager = new SettingsManager(this);
        partyManager   = new PartyManager(this);
        friendManager   = new FriendManager(this, database);
        requestManager  = new RequestManager(this);
        guiManager      = new GUIManager(this);
        api             = new FriendsAPI(friendManager, settingsManager);

        // Register commands
        registerCommands();

        // Register listeners
        registerListeners();

        // PlaceholderAPI hook
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            new FriendsExpansion(this, friendManager).register();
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

        getLogger().info("AdvancedFriends v" + getDescription().getVersion() + " enabled successfully.");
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
            getConfig().set("messages.prefix", "<gradient:#FF8C00:#FFD700>Friends >></gradient>");
            dirty = true;
        }

        String partyPrefix = getConfig().getString("messages.party-prefix", "");
        if (partyPrefix.isEmpty()) {
            getConfig().set("messages.party-prefix", "<gradient:#FF8C00:#FFD700>Party >></gradient>");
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

        // Cancel party invite tasks
        if (partyManager != null) {
            partyManager.cancelAll();
        }

        // Close database connection
        if (database != null) {
            database.close();
        }

        getLogger().info("AdvancedFriends disabled.");
    }

    /**
     * Initializes the SQLite database connection and schema.
     *
     * @return true if successful, false otherwise
     */
    private boolean initDatabase() {
        try {
            database = new SQLite(this);
            database.initialize();
            return true;
        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "Could not initialize database!", e);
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
        getLogger().info("AdvancedFriends configuration reloaded.");
    }

    // -----------------------------------------------
    // Static accessor
    // -----------------------------------------------

    public static AdvancedFriends getInstance() {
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

    public FriendsAPI getAPI() {
        return api;
    }

    public UpdateChecker getUpdateChecker() {
        return updateChecker;
    }

    public PartyManager getPartyManager() {
        return partyManager;
    }
}