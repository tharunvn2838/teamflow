package com.teamflow.analytics;

import com.teamflow.project.MilestoneResponse;
import com.teamflow.project.ProjectStatus;
import com.teamflow.task.TaskPriority;
import com.teamflow.task.TaskStatus;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Response DTO containers for server-side workspace analytics aggregations.
 */
public final class AnalyticsDtos {

    private AnalyticsDtos() {
    }

    @Getter
    @Builder
    public static class StatusCountItem {
        private final TaskStatus status;
        private final long count;
    }

    @Getter
    @Builder
    public static class PriorityCountItem {
        private final TaskPriority priority;
        private final long count;
    }

    @Getter
    @Builder
    public static class ProjectPerformanceItem {
        private final UUID projectId;
        private final String projectKey;
        private final String projectName;
        private final ProjectStatus status;
        private final LocalDate dueDate;
        private final long totalTasks;
        private final long completedTasks;
        private final long overdueTasks;
        private final double completionRatePercent;
    }

    @Getter
    @Builder
    public static class WorkloadMemberItem {
        private final UUID userId;
        private final String fullName;
        private final String avatarUrl;
        private final long assignedTasks;
        private final long completedTasks;
        private final long pendingTasks;
        private final long overdueTasks;
    }

    @Getter
    @Builder
    public static class TrendPoint {
        private final LocalDate date;
        private final long createdCount;
        private final long completedCount;
        private final long overdueSnapshotCount;
    }

    @Getter
    @Builder
    public static class TaskAnalyticsResponse {
        private final long totalTasks;
        private final long completedTasks;
        private final long pendingTasks;
        private final long inProgressTasks;
        private final long overdueTasks;
        private final long unassignedTasks;
        private final double completionRatePercent;
        private final List<StatusCountItem> statusDistribution;
        private final List<PriorityCountItem> priorityDistribution;
    }

    @Getter
    @Builder
    public static class ProjectAnalyticsResponse {
        private final long activeProjects;
        private final long completedProjects;
        private final long overdueProjects;
        private final List<ProjectPerformanceItem> projects;
        private final List<MilestoneResponse> upcomingMilestones;
    }

    @Getter
    @Builder
    public static class WorkloadAnalyticsResponse {
        private final long unassignedTasks;
        private final List<WorkloadMemberItem> members;
    }

    @Getter
    @Builder
    public static class TrendAnalyticsResponse {
        private final LocalDate from;
        private final LocalDate to;
        private final Double averageCompletionHours;
        private final long completedWithDurationCount;
        private final List<TrendPoint> dailyTrends;
    }

    @Getter
    @Builder
    public static class AnalyticsOverviewResponse {
        private final LocalDate from;
        private final LocalDate to;
        private final TaskAnalyticsResponse tasks;
        private final ProjectAnalyticsResponse projects;
        private final WorkloadAnalyticsResponse workload;
        private final TrendAnalyticsResponse trends;
        private final Map<String, String> metricDefinitions;
    }
}
