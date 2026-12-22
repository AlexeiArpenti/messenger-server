package com.messenger.server.service;

import com.messenger.server.dto.PresenceResponse;
import com.messenger.server.entity.User;
import com.messenger.server.repository.UserRepository;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class PresenceService {

    private final UserRepository userRepository;
    private final SimpMessagingTemplate messagingTemplate;

    // Пользователь и его активные WebSocket-сессии
    private final ConcurrentHashMap<String, Set<String>> activeSessions =
            new ConcurrentHashMap<>();

    public PresenceService(
            UserRepository userRepository,
            SimpMessagingTemplate messagingTemplate
    ) {
        this.userRepository = userRepository;
        this.messagingTemplate = messagingTemplate;
    }

    public void userConnected(String username, String sessionId) {

        Set<String> sessions = activeSessions.computeIfAbsent(
                username,
                key -> ConcurrentHashMap.newKeySet()
        );

        boolean wasOffline = sessions.isEmpty();

        sessions.add(sessionId);

        // Уведомляем только при первом подключении
        if (wasOffline) {
            publishStatus(username, "ONLINE");
        }
    }

    public void userDisconnected(String username, String sessionId) {

        Set<String> sessions = activeSessions.get(username);

        if (sessions == null) {
            return;
        }

        sessions.remove(sessionId);

        // Если больше нет активных подключений
        if (sessions.isEmpty()) {

            activeSessions.remove(username, sessions);

            publishStatus(username, "OFFLINE");
        }
    }

    private void publishStatus(String username, String status) {

        User user = userRepository.findByUsername(username)
                .orElse(null);

        if (user == null) {
            return;
        }

        PresenceResponse response = new PresenceResponse(
                user.getId(),
                user.getUsername(),
                status
        );

        messagingTemplate.convertAndSend(
                "/topic/presence",
                response
        );
    }

    public String getUserStatus(String username) {

        Set<String> sessions = activeSessions.get(username);

        if (sessions != null && !sessions.isEmpty()) {
            return "ONLINE";
        }

        return "OFFLINE";
    }
}