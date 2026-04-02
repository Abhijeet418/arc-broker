package com.broker.notification.config;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;

/**
 * Validates JWT on STOMP CONNECT and ensures users can only subscribe
 * to their own notification topics.
 */
@Slf4j
@Component
public class WebSocketAuthInterceptor implements ChannelInterceptor {

    private static final String USER_ID_ATTR = "authenticatedUserId";
    private final SecretKey signingKey;

    public WebSocketAuthInterceptor(@Value("${jwt.secret}") String secret) {
        this.signingKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(
                java.util.Base64.getEncoder().encodeToString(secret.getBytes())));
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null) return message;

        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            String authHeader = accessor.getFirstNativeHeader("Authorization");
            if (authHeader == null || !authHeader.startsWith("Bearer ")) {
                log.debug("WebSocket CONNECT rejected: missing or invalid Authorization header");
                throw new SecurityException("Missing or invalid Authorization header");
            }

            String token = authHeader.substring(7);
            try {
                Claims claims = Jwts.parser()
                        .verifyWith(signingKey)
                        .build()
                        .parseSignedClaims(token)
                        .getPayload();

                String userId = claims.getSubject();
                if (userId == null) {
                    throw new SecurityException("JWT has no subject");
                }

                // Store authenticated userId in session attributes for SUBSCRIBE validation
                accessor.getSessionAttributes().put(USER_ID_ATTR, userId);
                log.debug("WebSocket CONNECT authenticated: userId={}", userId);
            } catch (SecurityException e) {
                throw e;
            } catch (Exception e) {
                log.debug("WebSocket CONNECT JWT validation failed: {}", e.getMessage());
                throw new SecurityException("Invalid JWT token");
            }
        }

        if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
            String destination = accessor.getDestination();
            String authenticatedUserId = (String) accessor.getSessionAttributes().get(USER_ID_ATTR);

            if (authenticatedUserId == null) {
                log.warn("WebSocket SUBSCRIBE rejected: no authenticated user in session");
                throw new SecurityException("Not authenticated");
            }

            // Only allow subscribing to own notification topic
            if (destination != null && destination.startsWith("/topic/notifications/")) {
                String topicUserId = destination.substring("/topic/notifications/".length());
                if (!authenticatedUserId.equals(topicUserId)) {
                    log.warn("WebSocket SUBSCRIBE rejected: user {} tried to subscribe to topic for user {}",
                            authenticatedUserId, topicUserId);
                    throw new SecurityException("Cannot subscribe to another user's notifications");
                }
            }
        }

        return message;
    }
}
