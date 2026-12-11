package com.quiz.config;

import com.quiz.repository.GameRepository;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;

import java.security.Principal;
import java.util.UUID;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final QuizProperties properties;
    private final GameRepository gameRepository;

    public WebSocketConfig(QuizProperties properties, GameRepository gameRepository) {
        this.properties = properties;
        this.gameRepository = gameRepository;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        String[] origins = properties.getCorsAllowedOrigins().toArray(String[]::new);
        registry.addEndpoint("/ws")
                .setAllowedOriginPatterns(origins);
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic", "/queue");
        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
    }

    @Override
    public void configureWebSocketTransport(WebSocketTransportRegistration registration) {
        registration.setMessageSizeLimit(properties.getWebsocket().getMessageSizeLimitBytes());
        registration.setSendBufferSizeLimit(properties.getWebsocket().getSendBufferSizeLimitBytes());
        registration.setSendTimeLimit(properties.getWebsocket().getSendTimeLimitMs());
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
                if (accessor != null && StompCommand.CONNECT.equals(accessor.getCommand())) {
                    String playerId = accessor.getFirstNativeHeader("playerId");
                    String reconnectToken = accessor.getFirstNativeHeader("reconnectToken");
                    if (isValidToken(playerId, reconnectToken)) {
                        accessor.setUser(new StompPrincipal(playerId));
                    } else {
                        accessor.setUser(new StompPrincipal("anon_" + UUID.randomUUID()));
                    }
                }
                return message;
            }
        });
    }

    private boolean isValidToken(String playerId, String reconnectToken) {
        if (playerId == null || playerId.isBlank() || reconnectToken == null || reconnectToken.isBlank()) {
            return false;
        }
        return gameRepository.findByReconnectToken(reconnectToken)
                .map(game -> playerId.equals(game.getPlayerIdByReconnectToken().get(reconnectToken)))
                .orElse(false);
    }

    private record StompPrincipal(String name) implements Principal {
        @Override
        public String getName() {
            return name;
        }
    }
}
