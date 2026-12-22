
package com.messenger.server.controller;

import com.messenger.server.dto.CreatePrivateChatRequest;
import com.messenger.server.dto.CreateGroupChatRequest;
import com.messenger.server.dto.ChatResponse;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.security.core.Authentication;
import com.messenger.server.entity.Chat;
import com.messenger.server.entity.ChatMember;
import com.messenger.server.entity.User;
import com.messenger.server.repository.UserRepository;
import com.messenger.server.service.ChatService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import com.messenger.server.service.MessageService;

@RestController
@RequestMapping("/api/chats")
public class ChatController {
    private final SimpMessagingTemplate messagingTemplate;
    private final ChatService chatService;
    private final UserRepository userRepository;
    private final MessageService messageService;

    public ChatController(
            SimpMessagingTemplate messagingTemplate,
            ChatService chatService,
            UserRepository userRepository,
            MessageService messageService
    ) {
        this.messagingTemplate = messagingTemplate;
        this.chatService = chatService;
        this.userRepository = userRepository;
        this.messageService = messageService;
    }

    // Создание личного чата
    @PostMapping("/private")
    @ResponseStatus(HttpStatus.CREATED)
    public ChatResponse createPrivateChat(
            @Valid @RequestBody CreatePrivateChatRequest request,
            Authentication authentication
    ) {
        User currentUser = getCurrentUser(authentication);

        Chat chat = chatService.createPrivateChat(
                currentUser.getId(),
                request.getSecondUserId()
        );

        notifyChatCreated(chat);

        return new ChatResponse(
                chat,
                chatService.getChatDisplayName(chat, currentUser.getId())
        );
    }

    private void notifyChatCreated(Chat chat) {

        List<ChatMember> members =
                chatService.getChatMembers(chat.getId());

        for (ChatMember member : members) {

            Long userId = member.getUser().getId();

            ChatResponse response = new ChatResponse(
                    chat,
                    chatService.getChatDisplayName(chat, userId)
            );

            Map<String, Object> event = Map.of(
                    "type", "CHAT_CREATED",
                    "chat", response
            );

            messagingTemplate.convertAndSend(
                    "/topic/users/" + userId + "/chats",
                    (Object) event
            );
        }
    }

    // Добавление участников в существующую группу
    @PostMapping("/{chatId}/members")
    @ResponseStatus(HttpStatus.OK)
    public void addMembersToGroup(
            @PathVariable Long chatId,
            @RequestBody List<Long> memberIds,
            Authentication authentication
    ) {

        User currentUser = getCurrentUser(authentication);

        Chat chat = chatService.addMembersToGroup(
                chatId,
                currentUser.getId(),
                memberIds
        );

        // Уведомляем всех участников группы
        List<ChatMember> members =
                chatService.getChatMembers(chatId);

        for (ChatMember member : members) {

            Long userId = member.getUser().getId();

            ChatResponse response = new ChatResponse(
                    chat,
                    chatService.getChatDisplayName(chat, userId)
            );

            Map<String, Object> event = Map.of(
                    "type", "CHAT_MEMBERS_UPDATED",
                    "chat", response
            );

            messagingTemplate.convertAndSend(
                    "/topic/users/" + userId + "/chats",
                    (Object) event
            );
        }
    }

    // Создание группового чата
    @PostMapping("/group")
    @ResponseStatus(HttpStatus.CREATED)
    public ChatResponse createGroupChat(
            @Valid @RequestBody CreateGroupChatRequest request,
            Authentication authentication
    ) {
        User currentUser = getCurrentUser(authentication);

        Chat chat = chatService.createGroupChat(
                request.getName(),
                currentUser.getId(),
                request.getMemberIds()
        );

        notifyChatCreated(chat);

        return new ChatResponse(chat);
    }

    // Получение чатов текущего пользователя
    @GetMapping
    public List<ChatResponse> getMyChats(Authentication authentication) {

        User currentUser = getCurrentUser(authentication);

        return chatService.getUserChats(currentUser.getId())
                .stream()
                .map(chat -> new ChatResponse(
                        chat,
                        chatService.getChatDisplayName(
                                chat,
                                currentUser.getId()
                        ),
                        messageService.countUnreadMessages(
                                chat.getId(),
                                currentUser.getId()
                        )
                ))
                .toList();
    }

    // Получение участников чата
    @GetMapping("/{chatId}/members")
    public List<Map<String, Object>> getChatMembers(
            @PathVariable Long chatId,
            Authentication authentication
    ) {
        User currentUser = getCurrentUser(authentication);

        List<ChatMember> members = chatService.getChatMembers(chatId);

        boolean isMember = members.stream()
                .anyMatch(member ->
                        member.getUser().getId().equals(currentUser.getId())
                );

        if (!isMember) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You are not a member of this chat"
            );
        }

        return members.stream()
                .map(member -> Map.<String, Object>of(
                        "id", member.getUser().getId(),
                        "username", member.getUser().getUsername(),
                        "joinedAt", member.getJoinedAt()
                ))
                .toList();
    }

    // Скрытие чата только для текущего пользователя
    @DeleteMapping("/{chatId}/hide")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void hideChat(
            @PathVariable Long chatId,
            Authentication authentication
    ) {
        User currentUser = getCurrentUser(authentication);

        chatService.hideChat(chatId, currentUser.getId());

        Map<String, Object> event = Map.of(
                "type", "CHAT_HIDDEN",
                "chatId", chatId
        );

        messagingTemplate.convertAndSend(
                "/topic/users/" + currentUser.getId() + "/chats",
                (Object) event
        );
    }

    // Восстановление скрытого чата
    @PostMapping("/{chatId}/restore")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void restoreChat(
            @PathVariable Long chatId,
            Authentication authentication
    ) {
        User currentUser = getCurrentUser(authentication);

        chatService.restoreChat(chatId, currentUser.getId());

        Chat chat = chatService.getChatMembers(chatId)
                .get(0)
                .getChat();

        ChatResponse response = new ChatResponse(
                chat,
                chatService.getChatDisplayName(chat, currentUser.getId())
        );

        Map<String, Object> event = Map.of(
                "type", "CHAT_RESTORED",
                "chat", response
        );

        messagingTemplate.convertAndSend(
                "/topic/users/" + currentUser.getId() + "/chats",
                (Object) event
        );
    }

    @DeleteMapping("/{chatId}/delete-for-everyone")
    public ResponseEntity<Void> deleteChatForEveryone(
            @PathVariable Long chatId,
            Authentication authentication
    ) {
        User currentUser = getCurrentUser(authentication);

        // Запоминаем участников до удаления чата
        List<Long> memberIds = chatService.getChatMembers(chatId)
                .stream()
                .map(member -> member.getUser().getId())
                .toList();

        // Полностью удаляем чат
        chatService.deleteChatForEveryone(chatId, currentUser.getId());

        // Уведомляем всех участников
        Map<String, Object> event = Map.of(
                "type", "CHAT_DELETED",
                "chatId", chatId
        );

        for (Long memberId : memberIds) {
            messagingTemplate.convertAndSend(
                    "/topic/users/" + memberId + "/chats",
                    (Object) event
            );
        }

        return ResponseEntity.noContent().build();
    }

        private User getCurrentUser (Authentication authentication){
            return userRepository.findByUsername(authentication.getName())
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND,
                            "User not found"
                    ));
        }
    }


