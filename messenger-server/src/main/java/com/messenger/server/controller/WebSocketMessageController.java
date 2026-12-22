package com.messenger.server.controller;

import com.messenger.server.dto.MessageResponse;
import com.messenger.server.dto.WebSocketMessageRequest;
import com.messenger.server.entity.Message;
import com.messenger.server.entity.User;
import com.messenger.server.repository.UserRepository;
import com.messenger.server.service.MessageService;
import com.messenger.server.entity.ChatMember;
import com.messenger.server.repository.ChatMemberRepository;
import java.util.Map;
import java.util.List;

import jakarta.validation.Valid;

import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;

import java.security.Principal;

@Controller
public class WebSocketMessageController {
    private final ChatMemberRepository chatMemberRepository;
    private final MessageService messageService;
    private final UserRepository userRepository;
    private final SimpMessagingTemplate messagingTemplate;

    public WebSocketMessageController(
            MessageService messageService,
            UserRepository userRepository,
            ChatMemberRepository chatMemberRepository,
            SimpMessagingTemplate messagingTemplate
    ) {
        this.chatMemberRepository = chatMemberRepository;
        this.messageService = messageService;
        this.userRepository = userRepository;
        this.messagingTemplate = messagingTemplate;
    }

    @MessageMapping("/chats.send")
    public void sendMessage(
            @Valid @Payload WebSocketMessageRequest request,
            Principal principal
    ) {

        if (principal == null) {
            throw new AccessDeniedException("User is not authenticated");
        }

        User currentUser = userRepository.findByUsername(principal.getName())
                .orElseThrow(() ->
                        new AccessDeniedException("User not found"));

        MessageResponse response = messageService.sendMessageResponse(
                request.getChatId(),
                currentUser.getId(),
                request.getContent(),
                request.getReplyToMessageId()
        );


        messagingTemplate.convertAndSend(
                "/topic/chats/" + request.getChatId(),
                response
        );
        // Уведомляем всех участников чата об обновлении последнего сообщения
        Map<String, Object> event = Map.of(
                "type", "LAST_MESSAGE_UPDATED",
                "chatId", request.getChatId(),
                "message", response
        );

        List<ChatMember> members =
                chatMemberRepository.findByChatId(request.getChatId());

        for (ChatMember member : members) {
            Long userId = member.getUser().getId();

            messagingTemplate.convertAndSend(
                    "/topic/users/" + userId + "/chats",
                    (Object) event
            );
        }
    }
}