package com.teamflow.task;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Getter
@Builder
public class TaskResponse {

    private final UUID id;
    private final UUID workspaceId;
    private final UUID projectId;
    private final String projectName;
    private final String projectKey;
    private final String taskKey;
    private final String title;
    private final String description;
    private final TaskStatus status;
    private final TaskPriority priority;
    private final UUID creatorId;
    private final String creatorName;
    private final UUID assigneeId;
    private final String assigneeName;
    private final String assigneeEmail;
    private final LocalDate dueDate;
    private final boolean overdue;
    private final Integer estimatedMinutes;
    private final double position;
    private final Instant completedAt;
    private final List<LabelResponse> labels;
    private final long subtaskCount;
    private final long completedSubtaskCount;
    private final Long version;
    private final Instant createdAt;
    private final Instant updatedAt;
}
