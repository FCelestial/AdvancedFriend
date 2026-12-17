package top.miragedge.friends.managers;

import top.miragedge.friends.MiragEdgeFriends;
import top.miragedge.friends.model.OfflineMessage;
import top.miragedge.friends.storage.Database;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Manages offline messages between friends.
 * When a friend is offline and a private message is sent, it is stored in the
 * database and delivered when the recipient next joins the server.
 */
public class OfflineMessageManager {

    private final MiragEdgeFriends plugin;
    private final Database database;

    public OfflineMessageManager(MiragEdgeFriends plugin, Database database) {
        this.plugin = plugin;
        this.database = database;
    }

    /**
     * Saves an offline message from one player to another.
     *
     * @param from    UUID of the sender
     * @param to      UUID of the recipient
     * @param message the message content
     * @return CompletableFuture that completes when the operation finishes
     */
    public CompletableFuture<Void> saveMessage(UUID from, UUID to, String message) {
        return database.saveOfflineMessage(from, to, message);
    }

    /**
     * Retrieves all offline messages for a player.
     *
     * @param to UUID of the recipient
     * @return CompletableFuture resolving to a list of OfflineMessage objects
     */
    public CompletableFuture<List<OfflineMessage>> getMessages(UUID to) {
        return database.getOfflineMessages(to);
    }

    /**
     * Gets the count of unread offline messages for a player.
     *
     * @param to UUID of the recipient
     * @return CompletableFuture resolving to the unread count
     */
    public CompletableFuture<Integer> getUnreadCount(UUID to) {
        return database.getUnreadCount(to);
    }

    /**
     * Marks a single offline message as read.
     *
     * @param id the message ID
     * @return CompletableFuture that completes when the operation finishes
     */
    public CompletableFuture<Void> markRead(long id) {
        return database.markMessageRead(id);
    }

    /**
     * Deletes an offline message by its ID.
     *
     * @param id the message ID
     * @return CompletableFuture that completes when the operation finishes
     */
    public CompletableFuture<Void> deleteMessage(long id) {
        return database.deleteMessage(id);
    }
}