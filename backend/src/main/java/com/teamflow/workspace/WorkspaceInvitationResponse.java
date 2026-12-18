package com.teamflow.workspace;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
public class WorkspaceInvitationResponse {

    private final UUID id;
    private final UUID workspaceId;
    private final String workspaceName;
    private final String email;
    private final WorkspaceRole role;
    private final InvitationStatus status;
    private final String invitedByName;
    private final String invitedByEmail;
    private final Instant expiresAt;
    private final Instant createdAt;
}
