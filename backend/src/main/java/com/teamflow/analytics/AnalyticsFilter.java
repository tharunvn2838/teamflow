package com.teamflow.analytics;

import com.teamflow.task.TaskPriority;
import com.teamflow.task.TaskStatus;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDate;
import java.util.UUID;

@Getter
@Builder
public class AnalyticsFilter {

    private final LocalDate from;
    private final LocalDate to;
    private final UUID projectId;
    private final UUID assigneeId;
    private final TaskStatus status;
    private final TaskPriority priority;
    private final boolean includeArchived;
}
