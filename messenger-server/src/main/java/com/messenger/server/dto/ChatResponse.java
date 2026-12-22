
package com.messenger.server.dto;

import com.messenger.server.entity.Chat;
import java.time.LocalDateTime;

public class ChatResponse {

    private Long id;
    private String name;
    private String type;
    private LocalDateTime createdAt;
    private long unreadCount;

    public ChatResponse(Chat chat) {
        this(chat, chat.getName(), 0);
    }

    public ChatResponse(Chat chat, String displayName) {
        this(chat, displayName, 0);
    }

    public ChatResponse(Chat chat, String displayName, long unreadCount) {
        this.id = chat.getId();
        this.name = displayName;
        this.type = chat.getType().name();
        this.createdAt = chat.getCreatedAt();
        this.unreadCount = unreadCount;
    }

    public long getUnreadCount() {
        return unreadCount;
    }
    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getType() {
        return type;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
