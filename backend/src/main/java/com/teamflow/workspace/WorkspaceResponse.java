package com.teamflow.workspace;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
public class WorkspaceResponse {

    private final UUID id;
    private final String name;
    private final String slug;
    private final String description;
    private final UUID ownerId;
    private final String ownerName;
    private final WorkspaceRole currentUserRole;
    private final WorkspaceRole defaultMemberRole;
    private final boolean allowMemberInvites;
    private final long memberCount;
    private final Long version;
    private final Instant createdAt;
    private final Instant updatedAt;
}
