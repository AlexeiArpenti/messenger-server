
package com.messenger.server.security;

import com.messenger.server.entity.User;
import com.messenger.server.repository.ChatMemberRepository;
import com.messenger.server.repository.UserRepository;
import com.messenger.server.service.JwtService;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class JwtChannelInterceptor implements ChannelInterceptor {

    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final ChatMemberRepository chatMemberRepository;

    private static final Pattern CHAT_DESTINATION =
            Pattern.compile("^/topic/chats/(\\d+)(/read)?$");

    private static final Pattern USER_CHATS_DESTINATION =
            Pattern.compile("^/topic/users/(\\d+)/chats$");

    public JwtChannelInterceptor(
            JwtService jwtService,
            UserRepository userRepository,
            ChatMemberRepository chatMemberRepository
    ) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.chatMemberRepository = chatMemberRepository;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {

        StompHeaderAccessor accessor =
                MessageHeaderAccessor.getAccessor(
                        message,
                        StompHeaderAccessor.class
                );

        if (accessor == null) {
            return message;
        }

        // 1. Проверяем JWT при подключении
        if (StompCommand.CONNECT.equals(accessor.getCommand())) {

            String authorization =
                    accessor.getFirstNativeHeader("Authorization");

            if (authorization == null ||
                    !authorization.startsWith("Bearer ")) {
                throw new AccessDeniedException("Missing JWT token");
            }

            String token = authorization.substring(7);

            try {
                String username = jwtService.extractUsername(token);

                userRepository.findByUsername(username)
                        .orElseThrow(() ->
                                new AccessDeniedException("User not found"));

                UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(
                                username,
                                null,
                                List.of()
                        );

                accessor.setUser(authentication);

            } catch (Exception exception) {
                throw new AccessDeniedException("Invalid JWT token");
            }
        }

        // 2. Проверяем подписку на канал
        if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {

            if (accessor.getUser() == null) {
                throw new AccessDeniedException("User is not authenticated");
            }

            String destination = accessor.getDestination();

            // Канал статусов пользователей
            if ("/topic/presence".equals(destination)) {
                return message;
            }
            // Персональный канал обновлений списка чатов
            Matcher userChatsMatcher = destination == null
                    ? null
                    : USER_CHATS_DESTINATION.matcher(destination);

            if (userChatsMatcher != null && userChatsMatcher.matches()) {

                Long requestedUserId = Long.parseLong(userChatsMatcher.group(1));

                User currentUser = userRepository.findByUsername(
                        accessor.getUser().getName()
                ).orElseThrow(() ->
                        new AccessDeniedException("User not found"));

                if (!currentUser.getId().equals(requestedUserId)) {
                    throw new AccessDeniedException(
                            "You can only subscribe to your own chat notifications"
                    );
                }

                return message;
            }

            Matcher matcher = destination == null
                    ? null
                    : CHAT_DESTINATION.matcher(destination);

            if (matcher == null || !matcher.matches()) {
                throw new AccessDeniedException(
                        "Invalid subscription destination"
                );
            }

            Long chatId = Long.parseLong(matcher.group(1));

            User user = userRepository.findByUsername(
                    accessor.getUser().getName()
            ).orElseThrow(() ->
                    new AccessDeniedException("User not found"));

            boolean isMember =
                    chatMemberRepository.existsByChatIdAndUserId(
                            chatId,
                            user.getId()
                    );

            if (!isMember) {
                throw new AccessDeniedException(
                        "You are not a member of this chat"
                );
            }
        }

        // 3. Запрещаем отправлять сообщения напрямую в /topic
        if (StompCommand.SEND.equals(accessor.getCommand())) {

            String destination = accessor.getDestination();

            if (destination == null ||
                    !destination.equals("/app/chats.send")) {
                throw new AccessDeniedException(
                        "Sending to this destination is not allowed"
                );
            }
        }

        return message;
    }
}
