
package com.messenger.server.controller;

import com.messenger.server.dto.SendMessageRequest;
import com.messenger.server.dto.EditMessageRequest;
import com.messenger.server.dto.MessageResponse;
import com.messenger.server.dto.MessageReadEvent;
import com.messenger.server.entity.Message;
import com.messenger.server.entity.User;
import com.messenger.server.repository.UserRepository;
import com.messenger.server.service.MessageService;
import com.messenger.server.entity.ChatMember;
import com.messenger.server.repository.ChatMemberRepository;
import java.util.Map;
import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/chats/{chatId}/messages")
public class MessageController {
    private final ChatMemberRepository chatMemberRepository;
    private final MessageService messageService;
    private final UserRepository userRepository;
    private final SimpMessagingTemplate messagingTemplate;

    public MessageController(
            MessageService messageService,
            UserRepository userRepository,
            ChatMemberRepository chatMemberRepository,
            SimpMessagingTemplate messagingTemplate
    ) {
        this.messageService = messageService;
        this.userRepository = userRepository;
        this.chatMemberRepository = chatMemberRepository;
        this.messagingTemplate = messagingTemplate;
    }

    // Отправка сообщения
    @PostMapping
    public ResponseEntity<MessageResponse> sendMessage(
            @PathVariable Long chatId,
            @Valid @RequestBody SendMessageRequest request,
            Authentication authentication
    ) {
        User currentUser = getCurrentUser(authentication);

        MessageResponse response = messageService.sendMessageResponse(
                chatId,
                currentUser.getId(),
                request.getContent(),
                request.getReplyToMessageId()
        );


        // Уведомляем всех участников чата об обновлении последнего сообщения
        Map<String, Object> event = Map.of(
                "type", "LAST_MESSAGE_UPDATED",
                "chatId", chatId,
                "message", response
        );

        List<ChatMember> members = chatMemberRepository.findByChatId(chatId);

        for (ChatMember member : members) {
            Long userId = member.getUser().getId();

            messagingTemplate.convertAndSend(
                    "/topic/users/" + userId + "/chats",
                    (Object) event
            );
        }

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    // Получение истории сообщений

    @GetMapping
    public ResponseEntity<List<MessageResponse>> getMessages(
            @PathVariable Long chatId,
            Authentication authentication
    ) {
        User currentUser = getCurrentUser(authentication);

        List<MessageResponse> messages = messageService
                .getChatMessages(chatId, currentUser.getId())
                .stream()
                .map(message -> {
                    boolean read = false;

                    // Проверяем прочтение только собственных сообщений
                    if (message.getSender().getId().equals(currentUser.getId())) {
                        read = messageService.isMessageReadByOtherUser(
                                message.getId(),
                                currentUser.getId()
                        );
                    }

                    return new MessageResponse(
                            message,
                            read,
                            messageService.getMessageAttachments(message.getId())
                    );
                })
                .toList();

        return ResponseEntity.ok(messages);
    }


    // Редактирование сообщения
// Редактирование сообщения
    @PutMapping("/{messageId}")
    public ResponseEntity<MessageResponse> editMessage(
            @PathVariable Long chatId,
            @PathVariable Long messageId,
            @Valid @RequestBody EditMessageRequest request,
            Authentication authentication
    ) {
        User currentUser = getCurrentUser(authentication);

        // Сначала проверяем, что сообщение принадлежит этому чату
        Message existingMessage = messageService.getMessageById(messageId);

        if (!existingMessage.getChat().getId().equals(chatId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Message not found in this chat"
            );
        }

        Message message = messageService.editMessage(
                messageId,
                currentUser.getId(),
                request.getContent()
        );

        MessageResponse response = new MessageResponse(message);

        // Отправляем уведомление всем участникам чата
        java.util.Map<String, Object> event = java.util.Map.of(
                "type", "EDIT",
                "chatId", chatId,
                "message", response
        );

        messagingTemplate.convertAndSend(
                "/topic/chats/" + chatId,
                (Object) event
        );

        return ResponseEntity.ok(response);
    }

    // Удаление сообщения
    @DeleteMapping("/{messageId}")
    public ResponseEntity<Void> deleteMessage(
            @PathVariable Long chatId,
            @PathVariable Long messageId,
            Authentication authentication
    ) {
        User currentUser = getCurrentUser(authentication);

        Message message = messageService.getMessageById(messageId);

        if (!message.getChat().getId().equals(chatId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Message not found in this chat"
            );
        }

        messageService.deleteMessage(
                messageId,
                currentUser.getId()
        );

        java.util.Map<String, Object> event = java.util.Map.of(
                "type", "DELETE",
                "chatId", chatId,
                "messageId", messageId
        );

        messagingTemplate.convertAndSend(
                "/topic/chats/" + chatId,
                (Object) event
        );
        return ResponseEntity.noContent().build();
    }

    // Отметка входящих сообщений как прочитанных
    @PutMapping("/read")
    public ResponseEntity<Void> markMessagesAsRead(
            @PathVariable Long chatId,
            Authentication authentication
    ) {
        User currentUser = getCurrentUser(authentication);

        List<Long> newlyReadMessageIds =
                messageService.markChatMessagesAsRead(
                        chatId,
                        currentUser.getId()
                );

        // Отправляем уведомления о прочтении
        for (Long messageId : newlyReadMessageIds) {

            MessageReadEvent event = new MessageReadEvent(
                    chatId,
                    messageId,
                    currentUser.getId()
            );

            messagingTemplate.convertAndSend(
                    "/topic/chats/" + chatId + "/read",
                    event
            );
        }

        return ResponseEntity.noContent().build();
    }

    // Получение текущего пользователя
    private User getCurrentUser(Authentication authentication) {

        if (authentication == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "User is not authenticated"
            );
        }

        return userRepository.findByUsername(authentication.getName())
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "User not found"
                        )
                );
    }
}
