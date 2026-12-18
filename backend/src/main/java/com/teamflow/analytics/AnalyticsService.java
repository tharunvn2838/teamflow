package com.teamflow.analytics;

import com.teamflow.analytics.AnalyticsDtos.AnalyticsOverviewResponse;
import com.teamflow.analytics.AnalyticsDtos.PriorityCountItem;
import com.teamflow.analytics.AnalyticsDtos.ProjectAnalyticsResponse;
import com.teamflow.analytics.AnalyticsDtos.ProjectPerformanceItem;
import com.teamflow.analytics.AnalyticsDtos.StatusCountItem;
import com.teamflow.analytics.AnalyticsDtos.TaskAnalyticsResponse;
import com.teamflow.analytics.AnalyticsDtos.TrendAnalyticsResponse;
import com.teamflow.analytics.AnalyticsDtos.TrendPoint;
import com.teamflow.analytics.AnalyticsDtos.WorkloadAnalyticsResponse;
import com.teamflow.analytics.AnalyticsDtos.WorkloadMemberItem;
import com.teamflow.project.MilestoneResponse;
import com.teamflow.project.MilestoneService;
import com.teamflow.project.Project;
import com.teamflow.project.ProjectMilestoneRepository;
import com.teamflow.project.ProjectRepository;
import com.teamflow.project.ProjectStatus;
import com.teamflow.task.Task;
import com.teamflow.task.TaskPriority;
import com.teamflow.task.TaskRepository;
import com.teamflow.task.TaskStatus;
import com.teamflow.workspace.WorkspaceAuthorizationService;
import com.teamflow.workspace.WorkspaceMember;
import com.teamflow.workspace.WorkspaceMemberRepository;
import com.teamflow.workspace.WorkspacePermission;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Computes workspace analytics aggregations strictly from PostgreSQL rows,
 * handling zero denominators, archived filtering, and real historical bounds.
 */
@Service
@RequiredArgsConstructor
public class AnalyticsService {

    private final WorkspaceAuthorizationService authorizationService;
    private final WorkspaceMemberRepository memberRepository;
    private final ProjectRepository projectRepository;
    private final TaskRepository taskRepository;
    private final ProjectMilestoneRepository milestoneRepository;

    @Transactional(readOnly = true)
    public AnalyticsOverviewResponse getOverview(
            UUID workspaceId, UUID userId, AnalyticsFilter filter) {
        authorizationService.requirePermission(workspaceId, userId, WorkspacePermission.WORKSPACE_READ);
        DateWindow window = resolveWindow(filter);
        List<Project> allProjects = projectRepository.findAllByWorkspaceIdWithLead(workspaceId);
        List<Task> allTasks = taskRepository.findAllForWorkspaceAnalytics(workspaceId);
        List<Task> filteredTasks = applyTaskFilters(allTasks, filter, window);

        return AnalyticsOverviewResponse.builder()
                .from(window.from())
                .to(window.to())
                .tasks(computeTaskAnalytics(filteredTasks, window.today()))
                .projects(computeProjectAnalytics(workspaceId, allProjects, filteredTasks, filter, window.today()))
                .workload(computeWorkloadAnalytics(workspaceId, filteredTasks, filter, window.today()))
                .trends(computeTrendAnalytics(filteredTasks, window))
                .metricDefinitions(buildMetricDefinitions())
                .build();
    }

    @Transactional(readOnly = true)
    public TaskAnalyticsResponse getTaskAnalytics(
            UUID workspaceId, UUID userId, AnalyticsFilter filter) {
        authorizationService.requirePermission(workspaceId, userId, WorkspacePermission.WORKSPACE_READ);
        DateWindow window = resolveWindow(filter);
        List<Task> filtered = applyTaskFilters(
                taskRepository.findAllForWorkspaceAnalytics(workspaceId), filter, window);
        return computeTaskAnalytics(filtered, window.today());
    }

    @Transactional(readOnly = true)
    public ProjectAnalyticsResponse getProjectAnalytics(
            UUID workspaceId, UUID userId, AnalyticsFilter filter) {
        authorizationService.requirePermission(workspaceId, userId, WorkspacePermission.WORKSPACE_READ);
        DateWindow window = resolveWindow(filter);
        List<Project> allProjects = projectRepository.findAllByWorkspaceIdWithLead(workspaceId);
        List<Task> filtered = applyTaskFilters(
                taskRepository.findAllForWorkspaceAnalytics(workspaceId), filter, window);
        return computeProjectAnalytics(workspaceId, allProjects, filtered, filter, window.today());
    }

    @Transactional(readOnly = true)
    public WorkloadAnalyticsResponse getWorkloadAnalytics(
            UUID workspaceId, UUID userId, AnalyticsFilter filter) {
        authorizationService.requirePermission(workspaceId, userId, WorkspacePermission.WORKSPACE_READ);
        DateWindow window = resolveWindow(filter);
        List<Task> filtered = applyTaskFilters(
                taskRepository.findAllForWorkspaceAnalytics(workspaceId), filter, window);
        return computeWorkloadAnalytics(workspaceId, filtered, filter, window.today());
    }

    @Transactional(readOnly = true)
    public TrendAnalyticsResponse getTrendAnalytics(
            UUID workspaceId, UUID userId, AnalyticsFilter filter) {
        authorizationService.requirePermission(workspaceId, userId, WorkspacePermission.WORKSPACE_READ);
        DateWindow window = resolveWindow(filter);
        List<Task> filtered = applyTaskFilters(
                taskRepository.findAllForWorkspaceAnalytics(workspaceId), filter, window);
        return computeTrendAnalytics(filtered, window);
    }

    @Transactional(readOnly = true)
    public List<Task> getFilteredTasksForExport(
            UUID workspaceId, UUID userId, AnalyticsFilter filter) {
        authorizationService.requirePermission(workspaceId, userId, WorkspacePermission.WORKSPACE_READ);
        DateWindow window = resolveWindow(filter);
        return applyTaskFilters(taskRepository.findAllForWorkspaceAnalytics(workspaceId), filter, window);
    }

    private TaskAnalyticsResponse computeTaskAnalytics(List<Task> tasks, LocalDate today) {
        long total = tasks.size();
        long completed = 0;
        long inProgress = 0;
        long overdue = 0;
        long unassigned = 0;

        EnumMap<TaskStatus, Long> statusCounts = new EnumMap<>(TaskStatus.class);
        for (TaskStatus s : TaskStatus.values()) {
            statusCounts.put(s, 0L);
        }
        EnumMap<TaskPriority, Long> priorityCounts = new EnumMap<>(TaskPriority.class);
        for (TaskPriority p : TaskPriority.values()) {
            priorityCounts.put(p, 0L);
        }

        for (Task t : tasks) {
            statusCounts.put(t.getStatus(), statusCounts.get(t.getStatus()) + 1);
            priorityCounts.put(t.getPriority(), priorityCounts.get(t.getPriority()) + 1);
            if (t.getStatus() == TaskStatus.DONE) {
                completed++;
            } else {
                if (t.getStatus() == TaskStatus.IN_PROGRESS || t.getStatus() == TaskStatus.IN_REVIEW) {
                    inProgress++;
                }
                if (t.getDueDate() != null && t.getDueDate().isBefore(today)) {
                    overdue++;
                }
            }
            if (t.getAssignee() == null) {
                unassigned++;
            }
        }

        long pending = total - completed;
        double rate = total == 0 ? 0.0 : Math.round((completed * 1000.0) / total) / 10.0;

        List<StatusCountItem> statusList = new ArrayList<>();
        for (TaskStatus s : TaskStatus.values()) {
            statusList.add(StatusCountItem.builder().status(s).count(statusCounts.get(s)).build());
        }
        List<PriorityCountItem> priorityList = new ArrayList<>();
        for (TaskPriority p : TaskPriority.values()) {
            priorityList.add(PriorityCountItem.builder().priority(p).count(priorityCounts.get(p)).build());
        }

        return TaskAnalyticsResponse.builder()
                .totalTasks(total)
                .completedTasks(completed)
                .pendingTasks(pending)
                .inProgressTasks(inProgress)
                .overdueTasks(overdue)
                .unassignedTasks(unassigned)
                .completionRatePercent(rate)
                .statusDistribution(statusList)
                .priorityDistribution(priorityList)
                .build();
    }

    private ProjectAnalyticsResponse computeProjectAnalytics(
            UUID workspaceId,
            List<Project> allProjects,
            List<Task> filteredTasks,
            AnalyticsFilter filter,
            LocalDate today) {
        long active = 0;
        long completedProjects = 0;
        long overdueProjects = 0;

        List<Project> scopedProjects = new ArrayList<>();
        for (Project p : allProjects) {
            if (!filter.isIncludeArchived() && p.getStatus() == ProjectStatus.ARCHIVED) {
                continue;
            }
            if (filter.getProjectId() != null && !filter.getProjectId().equals(p.getId())) {
                continue;
            }
            scopedProjects.add(p);
            if (p.getStatus() == ProjectStatus.ACTIVE || p.getStatus() == ProjectStatus.PLANNED) {
                active++;
            }
            if (p.getStatus() == ProjectStatus.COMPLETED) {
                completedProjects++;
            }
            if (p.getDueDate() != null
                    && p.getDueDate().isBefore(today)
                    && p.getStatus() != ProjectStatus.COMPLETED
                    && p.getStatus() != ProjectStatus.ARCHIVED) {
                overdueProjects++;
            }
        }

        Map<UUID, long[]> taskAggByProject = new HashMap<>();
        for (Task t : filteredTasks) {
            long[] agg = taskAggByProject.computeIfAbsent(t.getProject().getId(), ignored -> new long[3]);
            agg[0]++; // total
            if (t.getStatus() == TaskStatus.DONE) {
                agg[1]++; // completed
            } else if (t.getDueDate() != null && t.getDueDate().isBefore(today)) {
                agg[2]++; // overdue
            }
        }

        List<ProjectPerformanceItem> items = new ArrayList<>();
        for (Project p : scopedProjects) {
            long[] agg = taskAggByProject.getOrDefault(p.getId(), new long[]{0L, 0L, 0L});
            double rate = agg[0] == 0 ? 0.0 : Math.round((agg[1] * 1000.0) / agg[0]) / 10.0;
            items.add(ProjectPerformanceItem.builder()
                    .projectId(p.getId())
                    .projectKey(p.getProjectKey())
                    .projectName(p.getName())
                    .status(p.getStatus())
                    .dueDate(p.getDueDate())
                    .totalTasks(agg[0])
                    .completedTasks(agg[1])
                    .overdueTasks(agg[2])
                    .completionRatePercent(rate)
                    .build());
        }

        List<MilestoneResponse> upcomingMilestones = milestoneRepository
                .findUpcomingByWorkspace(workspaceId, filter.getProjectId(), today)
                .stream()
                .limit(10)
                .map(MilestoneService::toResponse)
                .toList();

        return ProjectAnalyticsResponse.builder()
                .activeProjects(active)
                .completedProjects(completedProjects)
                .overdueProjects(overdueProjects)
                .projects(items)
                .upcomingMilestones(upcomingMilestones)
                .build();
    }

    private WorkloadAnalyticsResponse computeWorkloadAnalytics(
            UUID workspaceId, List<Task> filteredTasks, AnalyticsFilter filter, LocalDate today) {
        Map<UUID, long[]> counts = new HashMap<>();
        Map<UUID, WorkspaceMember> memberLookup = new LinkedHashMap<>();

        for (WorkspaceMember wm : memberRepository.findAllByWorkspaceIdWithUser(workspaceId)) {
            UUID uid = wm.getUser().getId();
            if (filter.getAssigneeId() != null && !filter.getAssigneeId().equals(uid)) {
                continue;
            }
            memberLookup.put(uid, wm);
            counts.put(uid, new long[4]); // assigned, completed, pending, overdue
        }

        long unassigned = 0;
        for (Task t : filteredTasks) {
            if (t.getAssignee() == null) {
                unassigned++;
                continue;
            }
            UUID uid = t.getAssignee().getId();
            long[] agg = counts.get(uid);
            if (agg == null) {
                continue;
            }
            agg[0]++;
            if (t.getStatus() == TaskStatus.DONE) {
                agg[1]++;
            } else {
                agg[2]++;
                if (t.getDueDate() != null && t.getDueDate().isBefore(today)) {
                    agg[3]++;
                }
            }
        }

        List<WorkloadMemberItem> rows = new ArrayList<>();
        for (Map.Entry<UUID, WorkspaceMember> entry : memberLookup.entrySet()) {
            WorkspaceMember wm = entry.getValue();
            long[] agg = counts.getOrDefault(entry.getKey(), new long[4]);
            rows.add(WorkloadMemberItem.builder()
                    .userId(entry.getKey())
                    .fullName(wm.getUser().getFullName())
                    .avatarUrl(wm.getUser().getAvatarUrl())
                    .assignedTasks(agg[0])
                    .completedTasks(agg[1])
                    .pendingTasks(agg[2])
                    .overdueTasks(agg[3])
                    .build());
        }

        return WorkloadAnalyticsResponse.builder()
                .unassignedTasks(unassigned)
                .members(rows)
                .build();
    }

    private TrendAnalyticsResponse computeTrendAnalytics(List<Task> tasks, DateWindow window) {
        Map<LocalDate, long[]> buckets = new LinkedHashMap<>();
        LocalDate cursor = window.from();
        while (!cursor.isAfter(window.to())) {
            buckets.put(cursor, new long[3]); // created, completed, overdueSnapshot
            cursor = cursor.plusDays(1);
        }

        double totalCompletionHours = 0.0;
        long completionSamples = 0;

        for (Task t : tasks) {
            LocalDate createdDate = t.getCreatedAt().atZone(ZoneOffset.UTC).toLocalDate();
            long[] createdBucket = buckets.get(createdDate);
            if (createdBucket != null) {
                createdBucket[0]++;
            }
            if (t.getCompletedAt() != null) {
                LocalDate completedDate = t.getCompletedAt().atZone(ZoneOffset.UTC).toLocalDate();
                long[] completedBucket = buckets.get(completedDate);
                if (completedBucket != null) {
                    completedBucket[1]++;
                }
                long minutes = Math.max(0L, Duration.between(t.getCreatedAt(), t.getCompletedAt()).toMinutes());
                totalCompletionHours += minutes / 60.0;
                completionSamples++;
            }
            if (t.getStatus() != TaskStatus.DONE
                    && t.getDueDate() != null
                    && !t.getDueDate().isBefore(window.from())
                    && !t.getDueDate().isAfter(window.to())
                    && t.getDueDate().isBefore(window.today())) {
                long[] dueBucket = buckets.get(t.getDueDate());
                if (dueBucket != null) {
                    dueBucket[2]++;
                }
            }
        }

        List<TrendPoint> points = new ArrayList<>(buckets.size());
        for (Map.Entry<LocalDate, long[]> entry : buckets.entrySet()) {
            long[] arr = entry.getValue();
            points.add(TrendPoint.builder()
                    .date(entry.getKey())
                    .createdCount(arr[0])
                    .completedCount(arr[1])
                    .overdueSnapshotCount(arr[2])
                    .build());
        }

        Double avgHours = completionSamples == 0
                ? null
                : Math.round((totalCompletionHours / completionSamples) * 10.0) / 10.0;

        return TrendAnalyticsResponse.builder()
                .from(window.from())
                .to(window.to())
                .averageCompletionHours(avgHours)
                .completedWithDurationCount(completionSamples)
                .dailyTrends(points)
                .build();
    }

    private List<Task> applyTaskFilters(
            List<Task> allTasks, AnalyticsFilter filter, DateWindow window) {
        List<Task> out = new ArrayList<>();
        boolean hasExplicitDateRange = filter.getFrom() != null || filter.getTo() != null;

        for (Task t : allTasks) {
            if (!filter.isIncludeArchived() && t.getProject().getStatus() == ProjectStatus.ARCHIVED) {
                continue;
            }
            if (filter.getProjectId() != null && !filter.getProjectId().equals(t.getProject().getId())) {
                continue;
            }
            if (filter.getAssigneeId() != null
                    && (t.getAssignee() == null || !filter.getAssigneeId().equals(t.getAssignee().getId()))) {
                continue;
            }
            if (filter.getStatus() != null && filter.getStatus() != t.getStatus()) {
                continue;
            }
            if (filter.getPriority() != null && filter.getPriority() != t.getPriority()) {
                continue;
            }
            if (hasExplicitDateRange) {
                LocalDate createdDate = t.getCreatedAt().atZone(ZoneOffset.UTC).toLocalDate();
                if (createdDate.isBefore(window.from()) || createdDate.isAfter(window.to())) {
                    continue;
                }
            }
            out.add(t);
        }
        return out;
    }

    private DateWindow resolveWindow(AnalyticsFilter filter) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate to = filter.getTo() != null ? filter.getTo() : today;
        LocalDate from = filter.getFrom() != null ? filter.getFrom() : to.minusDays(29);
        if (from.isAfter(to)) {
            from = to.minusDays(29);
        }
        return new DateWindow(from, to, today);
    }

    private Map<String, String> buildMetricDefinitions() {
        Map<String, String> defs = new LinkedHashMap<>();
        defs.put("completionRatePercent", "completedTasks / totalTasks * 100 (0.0 when totalTasks = 0).");
        defs.put("overdueTasks", "Open tasks (status != DONE) with dueDate strictly before today (UTC).");
        defs.put("averageCompletionHours", "Mean hours from task createdAt to completedAt for tasks with completedAt recorded.");
        defs.put("dailyTrends", "Exact daily counts grouped from task createdAt and completedAt timestamps; no backfill fabricated.");
        defs.put("workloadDisclaimer", "Assigned/completed counts reflect current workload distribution and not individual employee productivity.");
        return defs;
    }

    private record DateWindow(LocalDate from, LocalDate to, LocalDate today) {
    }
}
