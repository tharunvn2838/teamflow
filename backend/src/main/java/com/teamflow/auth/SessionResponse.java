package com.teamflow.auth;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
public class SessionResponse {

    private final UUID id;
    private final String userAgent;
    private final String ipAddress;
    private final Instant createdAt;
    private final Instant expiresAt;
    private final boolean current;
}
