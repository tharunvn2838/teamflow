package com.teamflow.auth;

import com.teamflow.user.UserResponse;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class AuthResponse {

    private final String accessToken;
    private final String tokenType;
    private final long expiresInSeconds;
    private final UserResponse user;
}
