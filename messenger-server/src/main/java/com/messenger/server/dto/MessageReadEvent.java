
package com.messenger.server.dto;

public class MessageReadEvent {

    private Long chatId;
    private Long messageId;
    private Long readerId;

    public MessageReadEvent() {
    }

    public MessageReadEvent(
            Long chatId,
            Long messageId,
            Long readerId
    ) {
        this.chatId = chatId;
        this.messageId = messageId;
        this.readerId = readerId;
    }

    public Long getChatId() {
        return chatId;
    }

    public Long getMessageId() {
        return messageId;
    }

    public Long getReaderId() {
        return readerId;
    }
}
