
package com.messenger.server.service;

import com.messenger.server.entity.*;
import com.messenger.server.repository.ChatRepository;
import com.messenger.server.repository.ChatMemberRepository;
import com.messenger.server.repository.MessageRepository;
import com.messenger.server.repository.UserRepository;
import com.messenger.server.repository.MessageReadRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.messenger.server.dto.MessageResponse;
import java.util.List;
import com.messenger.server.repository.AttachmentRepository;
import com.messenger.server.dto.AttachmentResponse;
import com.messenger.server.repository.HiddenChatRepository;
@Service
public class MessageService {
    private final AttachmentRepository attachmentRepository;
    private final MessageRepository messageRepository;
    private final ChatRepository chatRepository;
    private final ChatMemberRepository chatMemberRepository;
    private final UserRepository userRepository;
    private final MessageReadRepository messageReadRepository;
    private final HiddenChatRepository hiddenChatRepository;

    public MessageService(
            MessageRepository messageRepository,
            ChatRepository chatRepository,
            ChatMemberRepository chatMemberRepository,
            UserRepository userRepository,
            AttachmentRepository attachmentRepository,
            MessageReadRepository messageReadRepository,
            HiddenChatRepository hiddenChatRepository
    ) {
        this.messageRepository = messageRepository;
        this.chatRepository = chatRepository;
        this.chatMemberRepository = chatMemberRepository;
        this.userRepository = userRepository;
        this.attachmentRepository = attachmentRepository;
        this.messageReadRepository = messageReadRepository;
        this.hiddenChatRepository = hiddenChatRepository;
    }

    // Отправка сообщения

    @Transactional
    public Message sendMessage(
            Long chatId,
            Long senderId,
            String content
    ) {
        return sendMessage(chatId, senderId, content, null);
    }

    @Transactional
    public MessageResponse sendMessageResponse(
            Long chatId,
            Long senderId,
            String content,
            Long replyToMessageId
    ) {
        Message message = sendMessage(
                chatId,
                senderId,
                content,
                replyToMessageId
        );

        return new MessageResponse(message);
    }

    @Transactional
    public Message sendMessage(
            Long chatId,
            Long senderId,
            String content,
            Long replyToMessageId
    ) {

        if (content == null || content.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Message cannot be empty"
            );
        }

        Chat chat = chatRepository.findById(chatId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Chat not found"
                        )
                );

        User sender = userRepository.findById(senderId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "User not found"
                        )
                );

        boolean isMember =
                chatMemberRepository.existsByChatIdAndUserId(
                        chatId,
                        senderId
                );

        if (!isMember) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You are not a member of this chat"
            );
        }

        ChatMember senderMember = chatMemberRepository
                .findByChatIdAndUserId(chatId, senderId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.FORBIDDEN,
                                "You are not a member of this chat"
                        )
                );

        Message replyToMessage = null;

        if (replyToMessageId != null) {
            replyToMessage = messageRepository.findById(replyToMessageId)
                    .orElseThrow(() ->
                            new ResponseStatusException(
                                    HttpStatus.NOT_FOUND,
                                    "Reply message not found"
                            )
                    );

            if (!replyToMessage.getChat().getId().equals(chatId)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Cannot reply to a message from another chat"
                );
            }
        }

        if (senderMember.getVisibleFrom() != null
                && replyToMessage != null
                && replyToMessage.getCreatedAt().isBefore(senderMember.getVisibleFrom())) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Reply message not found"
            );
        }

        Message message = new Message(
                chat,
                sender,
                content.trim(),
                replyToMessage
        );

        Message savedMessage = messageRepository.save(message);

// Возвращаем скрытый чат получателям нового сообщения
// Восстанавливаем скрытый чат для всех участников,
// включая отправителя нового сообщения
        List<ChatMember> members =
                chatMemberRepository.findByChatId(chatId);

        for (ChatMember member : members) {

            Long memberId = member.getUser().getId();

            var hiddenChat = hiddenChatRepository
                    .findByChatIdAndUserId(chatId, memberId);

            if (hiddenChat.isPresent()) {

                // История становится видна начиная с нового сообщения
                member.setVisibleFrom(savedMessage.getCreatedAt());

                chatMemberRepository.save(member);

                hiddenChatRepository.delete(hiddenChat.get());
            }
        }

        return savedMessage;
    }


    // Получение истории сообщений
    @Transactional(readOnly = true)
    public List<Message> getChatMessages(Long chatId, Long userId) {

        if (!chatRepository.existsById(chatId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Chat not found"
            );
        }

        ChatMember member = chatMemberRepository
                .findByChatIdAndUserId(chatId, userId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.FORBIDDEN,
                                "You are not a member of this chat"
                        )
                );

        if (member.getVisibleFrom() == null) {
            return messageRepository.findByChatIdOrderByCreatedAtAsc(chatId);
        }

        return messageRepository
                .findByChatIdAndCreatedAtGreaterThanEqualOrderByCreatedAtAsc(
                        chatId,
                        member.getVisibleFrom()
                );
    }

    // Редактирование сообщения
    @Transactional
    public Message editMessage(
            Long messageId,
            Long userId,
            String newContent
    ) {

        Message message = messageRepository.findById(messageId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Message not found"
                        )
                );

        if (!message.getSender().getId().equals(userId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You can edit only your own messages"
            );
        }

        if (newContent == null || newContent.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Message cannot be empty"
            );
        }

        message.setContent(newContent.trim());

        return messageRepository.save(message);
    }

    // Получение сообщения по ID
    @Transactional(readOnly = true)
    public Message getMessageById(Long messageId) {
        return messageRepository.findById(messageId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Message not found"
                        )
                );
    }
    // Удаление сообщения
    @Transactional
    public void deleteMessage(Long messageId, Long userId) {

        Message message = messageRepository.findById(messageId)
                .orElseThrow(() ->
                        new ResponseStatusException(HttpStatus.NOT_FOUND, "Message not found"));

        if (!message.getSender().getId().equals(userId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You can delete only your own messages"
            );
        }

        // Сначала удаляем отметки о прочтении
        messageReadRepository.deleteByMessageId(messageId);

        // Затем удаляем само сообщение
        messageRepository.delete(message);
    }
    // Отметка входящих сообщений как прочитанных

    @Transactional
    public List<Long> markChatMessagesAsRead(
            Long chatId,
            Long userId
    ) {
        if (!chatRepository.existsById(chatId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Chat not found"
            );
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "User not found"
                        )
                );

        boolean isMember =
                chatMemberRepository.existsByChatIdAndUserId(
                        chatId,
                        userId
                );

        if (!isMember) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You are not a member of this chat"
            );
        }

        ChatMember member = chatMemberRepository
                .findByChatIdAndUserId(chatId, userId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.FORBIDDEN,
                                "You are not a member of this chat"
                        )
                );

        List<Message> messages =
                messageRepository
                        .findByChatIdAndSenderIdNotOrderByCreatedAtAsc(
                                chatId,
                                userId
                        )
                        .stream()
                        .filter(message ->
                                member.getVisibleFrom() == null ||
                                        !message.getCreatedAt().isBefore(member.getVisibleFrom())
                        )
                        .toList();

        List<Long> newlyReadMessageIds = new java.util.ArrayList<>();

        for (Message message : messages) {

            boolean alreadyRead =
                    messageReadRepository.existsByMessageIdAndUserId(
                            message.getId(),
                            userId
                    );

            if (!alreadyRead) {

                MessageRead messageRead =
                        new MessageRead(message, user);

                messageReadRepository.save(messageRead);

                newlyReadMessageIds.add(message.getId());
            }
        }

        return newlyReadMessageIds;
    }

    @Transactional(readOnly = true)
    public boolean isMessageReadByOtherUser(
            Long messageId,
            Long senderId
    ) {
        return messageReadRepository
                .existsByMessageIdAndUserIdNot(messageId, senderId);
    }

    @Transactional(readOnly = true)
    public List<AttachmentResponse> getMessageAttachments(Long messageId) {
        return attachmentRepository.findByMessageId(messageId)
                .stream()
                .map(AttachmentResponse::new)
                .toList();
    }

    @Transactional(readOnly = true)
    public long countUnreadMessages(Long chatId, Long userId) {

        ChatMember member = chatMemberRepository
                .findByChatIdAndUserId(chatId, userId)
                .orElse(null);

        if (member == null) {
            return 0;
        }

        List<Message> messages =
                messageRepository
                        .findByChatIdAndSenderIdNotOrderByCreatedAtAsc(
                                chatId,
                                userId
                        );

        return messages.stream()
                .filter(message ->
                        member.getVisibleFrom() == null ||
                                !message.getCreatedAt().isBefore(member.getVisibleFrom())
                )
                .filter(message ->
                        !messageReadRepository.existsByMessageIdAndUserId(
                                message.getId(),
                                userId
                        )
                )
                .count();
    }
}
