
package com.messenger.server.dto;

import com.messenger.server.entity.Message;

import java.time.LocalDateTime;
import java.util.List;
import java.util.ArrayList;

public class MessageResponse {

    private Long id;
    private Long chatId;
    private Long senderId;
    private String senderUsername;
    private String content;
    private LocalDateTime createdAt;
    private LocalDateTime editedAt;
    private boolean read;

    private Long replyToMessageId;
    private String replyToContent;
    private String replyToSenderUsername;

    private List<AttachmentResponse> attachments = new ArrayList<>();

    public MessageResponse(Message message) {
        this(message, false);
    }

    public MessageResponse(Message message, boolean read) {
        this(message, read, new ArrayList<>());
    }

    public MessageResponse(
            Message message,
            boolean read,
            List<AttachmentResponse> attachments
    ) {
        this.id = message.getId();
        this.chatId = message.getChat().getId();
        this.senderId = message.getSender().getId();
        this.senderUsername = message.getSender().getUsername();
        this.content = message.getContent();
        this.createdAt = message.getCreatedAt();
        this.editedAt = message.getEditedAt();
        this.read = read;
        this.attachments = attachments;

        Message reply = message.getReplyToMessage();

        if (reply != null) {
            this.replyToMessageId = reply.getId();
            this.replyToContent = reply.getContent();
            this.replyToSenderUsername = reply.getSender().getUsername();
        }
    }

    public Long getId() {
        return id;
    }

    public Long getChatId() {
        return chatId;
    }

    public Long getSenderId() {
        return senderId;
    }

    public String getSenderUsername() {
        return senderUsername;
    }

    public String getContent() {
        return content;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getEditedAt() {
        return editedAt;
    }

    public boolean isRead() {
        return read;
    }

    public Long getReplyToMessageId() {
        return replyToMessageId;
    }

    public String getReplyToContent() {
        return replyToContent;
    }

    public String getReplyToSenderUsername() {
        return replyToSenderUsername;
    }

    public List<AttachmentResponse> getAttachments() {
        return attachments;
    }
}
