package me.execute.advancedfriends.utils;

import me.execute.advancedfriends.AdvancedFriends;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.Scanner;
import java.util.function.Consumer;

/**
 * Checks for plugin updates against the SpigotMC API.
 * Runs asynchronously to avoid blocking the main thread.
 *
 * Usage:
 *   new UpdateChecker(plugin, resourceId).check(latestVersion -> { ... });
 */
public class UpdateChecker implements Listener {

    private final AdvancedFriends plugin;
    private final int resourceId;

    /** Cached latest version string, null if not yet fetched or fetch failed. */
    private String latestVersion = null;

    public UpdateChecker(AdvancedFriends plugin, int resourceId) {
        this.plugin     = plugin;
        this.resourceId = resourceId;
    }

    /**
     * Fetches the latest version from SpigotMC asynchronously,
     * then calls the consumer on the main thread with the result.
     *
     * @param consumer receives the latest version string, or null on failure
     */
    public void check(Consumer<String> consumer) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                URL url = new URL("https://api.spigotmc.org/legacy/update.php?resource=" + resourceId);
                try (InputStream is = url.openStream();
                     Scanner scanner = new Scanner(is)) {
                    if (scanner.hasNext()) {
                        String version = scanner.next();
                        latestVersion = version;
                        Bukkit.getScheduler().runTask(plugin, () -> consumer.accept(version));
                    }
                }
            } catch (IOException e) {
                // Silently ignore — no internet or SpigotMC down
                plugin.getLogger().info("Could not check for updates: " + e.getMessage());
            }
        });
    }

    /**
     * Returns true if a newer version is available.
     * Compares current vs latest using simple string inequality.
     *
     * @param latestVersion the version returned by SpigotMC
     * @return true if an update is available
     */
    public boolean isOutdated(String latestVersion) {
        return !plugin.getDescription().getVersion().equalsIgnoreCase(latestVersion);
    }

    /**
     * Returns the cached latest version, or null if not yet fetched.
     */
    public String getLatestVersion() {
        return latestVersion;
    }

    // -----------------------------------------------
    // Join notification listener
    // -----------------------------------------------

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (!plugin.getConfig().getBoolean("update-checker.notify-on-join", true)) return;

        Player player = event.getPlayer();
        if (!player.hasPermission("advancedfriends.admin")) return;
        if (latestVersion == null) return;
        if (!isOutdated(latestVersion)) return;

        // Delay slightly so it appears after join messages
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            ChatUtil.sendPrefixed(player,
                    "&eAn update is available for AdvancedFriends!");
            ChatUtil.sendPrefixed(player,
                    "&7Current: &c" + plugin.getDescription().getVersion()
                            + " &7→ Latest: &a" + latestVersion);
            ChatUtil.sendPrefixed(player,
                    "&7Download: &bhttps://spigotmc.org/resources/" + resourceId);
        }, 40L);
    }
}