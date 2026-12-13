package com.sachin.chatapp.config;

import com.sachin.chatapp.model.User;
import com.sachin.chatapp.repository.UserRepository;
import com.sachin.chatapp.service.PresenceService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;


@Slf4j
@Configuration
@EnableWebSocketMessageBroker
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final TokenProvider tokenProvider;
    private final UserRepository userRepository;
    private final PresenceService presenceService;

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws")
                .setAllowedOrigins("http://localhost:3000")
                .withSockJS();
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic/");
        registry.setApplicationDestinationPrefixes("/app");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @SuppressWarnings("unchecked")
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                try {
                    StompHeaderAccessor accessor = StompHeaderAccessor.wrap(message);
                    StompCommand command = accessor.getCommand();

                    if (StompCommand.CONNECT.equals(command)) {
                        resolveUser(accessor).ifPresent(user -> {
                            String sessionId = accessor.getSessionId();
                            String platform = Optional.ofNullable(accessor.getFirstNativeHeader("platform"))
                                    .orElse("web");
                            presenceService.setOnline(user.getId(), sessionId, platform, null);
                            Map<String, Object> attrs = accessor.getSessionAttributes();
                            if (attrs != null) {
                                attrs.put("presenceUserId", user.getId().toString());
                            }
                            log.debug("Presence ONLINE for {} (session {})", user.getEmail(), sessionId);
                        });
                    } else if (StompCommand.DISCONNECT.equals(command)) {
                        Map<String, Object> attrs = accessor.getSessionAttributes();
                        if (attrs != null && attrs.get("presenceUserId") != null) {
                            UUID userId = UUID.fromString(attrs.get("presenceUserId").toString());
                            presenceService.setOffline(userId, accessor.getSessionId());
                            log.debug("Presence OFFLINE for {} (session {})", userId, accessor.getSessionId());
                        }
                    }
                } catch (Exception e) {
                    // Presence must never break the WebSocket handshake/message flow.
                    log.warn("Presence interceptor degraded: {}", e.getMessage());
                }
                return message;
            }

            private Optional<User> resolveUser(StompHeaderAccessor accessor) {
                String jwt = firstNonNull(
                        accessor.getFirstNativeHeader(JwtConstants.TOKEN_HEADER),
                        accessor.getFirstNativeHeader("Authorization"),
                        accessor.getFirstNativeHeader("authorization"));
                if (jwt == null) {
                    return Optional.empty();
                }
                if (!jwt.startsWith(JwtConstants.TOKEN_PREFIX)) {
                    jwt = JwtConstants.TOKEN_PREFIX + jwt;
                }
                Object email = tokenProvider.getClaimsFromToken(jwt).get(JwtConstants.EMAIL);
                if (email == null) {
                    return Optional.empty();
                }
                return userRepository.findByEmail(email.toString());
            }

            private String firstNonNull(String... values) {
                for (String v : values) {
                    if (v != null) return v;
                }
                return null;
            }
        });
    }
}
