package com.teamflow.workspace;

import com.teamflow.project.ProjectResponse;
import com.teamflow.task.TaskResponse;
import lombok.Builder;
import lombok.Getter;

import java.util.List;

@Getter
@Builder
public class DashboardSummaryResponse {

    private final long activeProjects;
    private final long totalTasks;
    private final long assignedToMe;
    private final long completedTasks;
    private final long overdueTasks;
    private final List<ProjectResponse> projects;
    private final List<TaskResponse> upcomingDeadlines;
    private final List<TaskResponse> recentlyUpdatedTasks;
}
