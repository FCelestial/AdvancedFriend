package top.miragedge.friends.gui;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.UUID;

/**
 * Base {@link InventoryHolder} for all friend-system GUIs.
 *
 * <p>Every GUI inventory opened by the friends plugin uses a subclass of this
 * holder so {@code InventoryClickListener} can detect and dispatch clicks to the
 * right page handler.</p>
 */
public class FriendGUIHolder implements InventoryHolder {

    /** The page ID of this GUI (see {@link GuiNavigator} constants). */
    private final String pageId;

    /** The UUID of the player viewing this GUI. */
    private final UUID viewerUUID;

    public FriendGUIHolder(String pageId, UUID viewerUUID) {
        this.pageId = pageId;
        this.viewerUUID = viewerUUID;
    }

    /**
     * @return the page ID used for click dispatch
     */
    public String getPageId() {
        return pageId;
    }

    /**
     * @return the UUID of the player viewing this GUI
     */
    public UUID getViewerUUID() {
        return viewerUUID;
    }

    @Override
    public Inventory getInventory() {
        return null;
    }
}