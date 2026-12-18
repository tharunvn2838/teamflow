package com.teamflow.project;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Getter
@Builder
public class MilestoneResponse {

    private final UUID id;
    private final UUID workspaceId;
    private final UUID projectId;
    private final String projectKey;
    private final String projectName;
    private final String title;
    private final String description;
    private final LocalDate targetDate;
    private final boolean completed;
    private final Instant completedAt;
    private final UUID createdById;
    private final String createdByName;
    private final Long version;
    private final Instant createdAt;
    private final Instant updatedAt;
}
