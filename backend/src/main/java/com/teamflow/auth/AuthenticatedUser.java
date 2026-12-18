package com.teamflow.auth;

import java.util.UUID;

/**
 * Authenticated user principal placed in Spring SecurityContext after JWT validation.
 */
public record AuthenticatedUser(
        UUID userId,
        String email,
        String fullName
) {
}
