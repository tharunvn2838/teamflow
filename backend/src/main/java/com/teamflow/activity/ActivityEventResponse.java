package com.teamflow.activity;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
public class ActivityEventResponse {

    private final UUID id;
    private final UUID workspaceId;
    private final UUID projectId;
    private final UUID taskId;
    private final UUID actorId;
    private final String actorName;
    private final String actorAvatarUrl;
    private final String actionType;
    private final String resourceType;
    private final UUID resourceId;
    private final String description;
    private final String metadataJson;
    private final Instant createdAt;
}
