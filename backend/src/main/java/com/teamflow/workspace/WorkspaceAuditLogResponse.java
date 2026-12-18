package com.teamflow.workspace;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
public class WorkspaceAuditLogResponse {

    private final UUID id;
    private final String action;
    private final String actorName;
    private final String actorEmail;
    private final String targetType;
    private final UUID targetId;
    private final String details;
    private final Instant createdAt;
}
