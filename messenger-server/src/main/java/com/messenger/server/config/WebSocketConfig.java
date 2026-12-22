package com.messenger.server.config;
import com.messenger.server.security.JwtChannelInterceptor;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final JwtChannelInterceptor jwtChannelInterceptor;

    public WebSocketConfig(JwtChannelInterceptor jwtChannelInterceptor) {
        this.jwtChannelInterceptor = jwtChannelInterceptor;
    }
    @Override
    public void configureMessageBroker(MessageBrokerRegistry config) {

        // Адреса, на которые сервер отправляет сообщения клиентам
        config.enableSimpleBroker("/topic");

        // Префикс для сообщений, которые клиент отправляет серверу
        config.setApplicationDestinationPrefixes("/app");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(jwtChannelInterceptor);
    }
    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {

        // Точка подключения WebSocket
        registry.addEndpoint("/ws")
                .setAllowedOriginPatterns("*");
    }
}