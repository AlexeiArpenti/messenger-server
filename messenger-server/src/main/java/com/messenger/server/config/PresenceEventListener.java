package com.messenger.server.config;

import com.messenger.server.service.PresenceService;

import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

@Component
public class PresenceEventListener {

    private final PresenceService presenceService;

    public PresenceEventListener(PresenceService presenceService) {
        this.presenceService = presenceService;
    }

    @EventListener
    public void handleSessionConnected(SessionConnectedEvent event) {

        StompHeaderAccessor accessor =
                StompHeaderAccessor.wrap(event.getMessage());

        Authentication user = (Authentication) accessor.getUser();

        if (user == null) {
            return;
        }

        String username = user.getName();
        String sessionId = accessor.getSessionId();

        if (sessionId != null) {
            presenceService.userConnected(username, sessionId);
        }
    }

    @EventListener
    public void handleSessionDisconnect(SessionDisconnectEvent event) {

        StompHeaderAccessor accessor =
                StompHeaderAccessor.wrap(event.getMessage());

        Authentication user = (Authentication) accessor.getUser();

        if (user == null) {
            return;
        }

        String username = user.getName();
        String sessionId = accessor.getSessionId();

        if (sessionId != null) {
            presenceService.userDisconnected(username, sessionId);
        }
    }
}