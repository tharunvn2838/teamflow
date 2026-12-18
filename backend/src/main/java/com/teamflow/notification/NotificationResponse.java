package com.teamflow.notification;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
public class NotificationResponse {

    private final UUID id;
    private final UUID recipientId;
    private final UUID actorId;
    private final String actorName;
    private final String actorAvatarUrl;
    private final UUID workspaceId;
    private final String workspaceName;
    private final NotificationType type;
    private final String title;
    private final String message;
    private final String resourceType;
    private final UUID resourceId;
    private final String actionUrl;
    private final boolean read;
    private final Instant readAt;
    private final Instant createdAt;
}
