package com.teamflow.user;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
public class UserResponse {

    private final UUID id;
    private final String email;
    private final String fullName;
    private final String avatarUrl;
    private final boolean emailVerified;
    private final boolean active;
    private final String timezone;
    private final Instant createdAt;
    private final Instant updatedAt;
}
