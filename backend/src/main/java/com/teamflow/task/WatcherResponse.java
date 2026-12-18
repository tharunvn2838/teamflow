package com.teamflow.task;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
public class WatcherResponse {

    private final UUID userId;
    private final String fullName;
    private final String email;
    private final String avatarUrl;
    private final Instant subscribedAt;
}
