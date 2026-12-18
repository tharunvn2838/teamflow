package com.teamflow.project;

import com.teamflow.task.TaskPriority;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Getter
@Builder
public class ProjectResponse {

    private final UUID id;
    private final UUID workspaceId;
    private final String projectKey;
    private final String name;
    private final String description;
    private final ProjectStatus status;
    private final TaskPriority priority;
    private final UUID leadId;
    private final String leadName;
    private final LocalDate startDate;
    private final LocalDate dueDate;
    private final Instant archivedAt;
    private final UUID createdById;
    private final String createdByName;
    private final long totalTasks;
    private final long completedTasks;
    private final Long version;
    private final Instant createdAt;
    private final Instant updatedAt;
}
