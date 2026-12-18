package com.teamflow.notification;

import com.teamflow.auth.AuthenticatedUser;
import com.teamflow.auth.JwtService;
import com.teamflow.user.User;
import com.teamflow.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Component;

import java.security.Principal;
import java.util.List;
import java.util.UUID;

/**
 * Authenticates STOMP CONNECT frames via Authorization Bearer JWT header
 * and authorizes SUBSCRIBE frames strictly for the caller's own notification queue.
 */
@Component
@RequiredArgsConstructor
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    public static final String USER_NOTIFICATIONS_DESTINATION = "/user/queue/notifications";

    private final JwtService jwtService;
    private final UserRepository userRepository;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor =
                MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null) {
            return message;
        }

        StompCommand command = accessor.getCommand();
        if (StompCommand.CONNECT.equals(command)) {
            String authHeader = accessor.getFirstNativeHeader("Authorization");
            if (authHeader == null || !authHeader.startsWith("Bearer ")) {
                throw new AccessDeniedException("Missing Bearer token on WebSocket CONNECT");
            }
            String token = authHeader.substring(7);
            AuthenticatedUser authenticated = jwtService.parseAndValidate(token)
                    .orElseThrow(() -> new AccessDeniedException("Invalid or expired WebSocket JWT"));

            User user = userRepository.findById(authenticated.userId())
                    .filter(User::isActive)
                    .orElseThrow(() -> new AccessDeniedException("Account inactive or not found"));

            Principal principal = new StompPrincipal(user.getId(), authenticated);
            accessor.setUser(principal);
        } else if (StompCommand.SUBSCRIBE.equals(command)) {
            Principal userPrincipal = accessor.getUser();
            if (userPrincipal == null) {
                throw new AccessDeniedException("Unauthenticated STOMP subscription attempt");
            }
            String destination = accessor.getDestination();
            if (!USER_NOTIFICATIONS_DESTINATION.equals(destination)) {
                throw new AccessDeniedException("Unauthorized STOMP subscription destination");
            }
            // Re-verify account remains active when opening subscription
            if (userPrincipal instanceof StompPrincipal sp) {
                boolean active = userRepository.findById(sp.getUserId())
                        .map(User::isActive)
                        .orElse(false);
                if (!active) {
                    throw new AccessDeniedException("Account revoked");
                }
            }
        }

        return message;
    }

    public static class StompPrincipal extends UsernamePasswordAuthenticationToken {
        private final UUID userId;

        public StompPrincipal(UUID userId, AuthenticatedUser authenticatedUser) {
            super(authenticatedUser, null, List.of());
            this.userId = userId;
        }

        public UUID getUserId() {
            return userId;
        }

        @Override
        public String getName() {
            return userId.toString();
        }
    }
}
