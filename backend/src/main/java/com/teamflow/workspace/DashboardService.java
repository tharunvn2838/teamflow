package com.teamflow.workspace;

import com.teamflow.project.ProjectRepository;
import com.teamflow.project.ProjectResponse;
import com.teamflow.project.ProjectService;
import com.teamflow.project.ProjectStatus;
import com.teamflow.task.Task;
import com.teamflow.task.TaskRepository;
import com.teamflow.task.TaskResponse;
import com.teamflow.task.TaskService;
import com.teamflow.task.TaskStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Computes real PostgreSQL-backed operational summary metrics for the user's active workspace.
 */
@Service
@RequiredArgsConstructor
public class DashboardService {

    private final WorkspaceAuthorizationService authorizationService;
    private final ProjectRepository projectRepository;
    private final ProjectService projectService;
    private final TaskRepository taskRepository;
    private final TaskService taskService;

    @Transactional(readOnly = true)
    public DashboardSummaryResponse getWorkspaceSummary(UUID workspaceId, UUID userId) {
        authorizationService.requirePermission(
                workspaceId, userId, WorkspacePermission.WORKSPACE_READ);

        LocalDate today = LocalDate.now();
        long activeProjects = projectRepository.countByWorkspaceIdAndStatusNot(
                workspaceId, ProjectStatus.ARCHIVED);
        long totalTasks = taskRepository.countByWorkspaceId(workspaceId);
        long assignedToMe = taskRepository.countByWorkspaceIdAndAssigneeId(workspaceId, userId);
        long completedTasks = taskRepository.countByWorkspaceIdAndStatus(workspaceId, TaskStatus.DONE);
        long overdueTasks = taskRepository.countOverdueByWorkspaceId(workspaceId, today);

        List<ProjectResponse> projects = projectService.listProjects(workspaceId, userId, false)
                .stream()
                .limit(6)
                .toList();

        List<Task> upcomingEntities = taskRepository.findUpcomingDeadlines(
                workspaceId, today, today.plusDays(7), PageRequest.of(0, 6));
        List<Task> recentEntities = taskRepository.findRecentlyUpdated(
                workspaceId, PageRequest.of(0, 6));

        List<TaskResponse> upcomingDeadlines = taskService.enrichTaskList(upcomingEntities);
        List<TaskResponse> recentlyUpdatedTasks = taskService.enrichTaskList(recentEntities);

        return DashboardSummaryResponse.builder()
                .activeProjects(activeProjects)
                .totalTasks(totalTasks)
                .assignedToMe(assignedToMe)
                .completedTasks(completedTasks)
                .overdueTasks(overdueTasks)
                .projects(projects)
                .upcomingDeadlines(upcomingDeadlines)
                .recentlyUpdatedTasks(recentlyUpdatedTasks)
                .build();
    }
}
