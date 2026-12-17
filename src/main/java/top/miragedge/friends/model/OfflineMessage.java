package top.miragedge.friends.model;

import java.util.UUID;

/**
 * 离线留言模型。
 */
public class OfflineMessage {

    private long id;
    private UUID fromUuid;
    private UUID toUuid;
    private String message;
    private long sentAt;
    private boolean read;

    public OfflineMessage() {
    }

    public OfflineMessage(long id, UUID fromUuid, UUID toUuid, String message, long sentAt, boolean read) {
        this.id = id;
        this.fromUuid = fromUuid;
        this.toUuid = toUuid;
        this.message = message;
        this.sentAt = sentAt;
        this.read = read;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public UUID getFromUuid() {
        return fromUuid;
    }

    public void setFromUuid(UUID fromUuid) {
        this.fromUuid = fromUuid;
    }

    public UUID getToUuid() {
        return toUuid;
    }

    public void setToUuid(UUID toUuid) {
        this.toUuid = toUuid;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public long getSentAt() {
        return sentAt;
    }

    public void setSentAt(long sentAt) {
        this.sentAt = sentAt;
    }

    public boolean isRead() {
        return read;
    }

    public void setRead(boolean read) {
        this.read = read;
    }
}