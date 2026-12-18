package com.teamflow.analytics;

import com.teamflow.project.Project;
import com.teamflow.project.ProjectMilestoneRepository;
import com.teamflow.project.ProjectRepository;
import com.teamflow.project.ProjectStatus;
import com.teamflow.task.Task;
import com.teamflow.task.TaskPriority;
import com.teamflow.task.TaskRepository;
import com.teamflow.task.TaskStatus;
import com.teamflow.user.User;
import com.teamflow.workspace.Workspace;
import com.teamflow.workspace.WorkspaceAuthorizationService;
import com.teamflow.workspace.WorkspaceMember;
import com.teamflow.workspace.WorkspaceMemberRepository;
import com.teamflow.workspace.WorkspacePermission;
import com.teamflow.workspace.WorkspaceRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AnalyticsAndCsvExportTest {

    @Mock private WorkspaceAuthorizationService authorizationService;
    @Mock private WorkspaceMemberRepository memberRepository;
    @Mock private ProjectRepository projectRepository;
    @Mock private TaskRepository taskRepository;
    @Mock private ProjectMilestoneRepository milestoneRepository;

    @Test
    void computesRealAggregationsHandlesZeroDenominatorsAndNeutralizesCsvFormulas() {
        AnalyticsService analyticsService = new AnalyticsService(
                authorizationService, memberRepository, projectRepository, taskRepository, milestoneRepository);
        CsvExportService csvExportService = new CsvExportService(analyticsService);

        UUID wsId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        Workspace ws = Workspace.builder().name("Eng").slug("eng").build();
        ws.setId(wsId);
        User alice = User.builder().email("a@t.dev").fullName("=Alice+Admin").passwordHash("x").build();
        alice.setId(userId);

        Project activeProj = Project.builder()
                .workspace(ws).projectKey("CORE").name("Core").status(ProjectStatus.ACTIVE).build();
        activeProj.setId(UUID.randomUUID());
        Project archivedProj = Project.builder()
                .workspace(ws).projectKey("OLD").name("Archived").status(ProjectStatus.ARCHIVED).build();
        archivedProj.setId(UUID.randomUUID());

        Instant now = Instant.now();
        Task doneTask = Task.builder()
                .workspace(ws).project(activeProj).taskKey("CORE-1").title("=HYPERLINK(\"http://evil\")")
                .status(TaskStatus.DONE).priority(TaskPriority.HIGH)
                .creator(alice).assignee(alice)
                .completedAt(now)
                .build();
        doneTask.setId(UUID.randomUUID());
        doneTask.setCreatedAt(now.minus(12, ChronoUnit.HOURS));

        Task overdueTask = Task.builder()
                .workspace(ws).project(activeProj).taskKey("CORE-2").title("+cmd|' /C calc'!A0")
                .status(TaskStatus.IN_PROGRESS).priority(TaskPriority.URGENT)
                .creator(alice).assignee(null)
                .dueDate(LocalDate.now(ZoneOffset.UTC).minusDays(2))
                .build();
        overdueTask.setId(UUID.randomUUID());
        overdueTask.setCreatedAt(now.minus(24, ChronoUnit.HOURS));

        Task archivedTask = Task.builder()
                .workspace(ws).project(archivedProj).taskKey("OLD-1").title("Hidden")
                .status(TaskStatus.TODO).priority(TaskPriority.LOW).creator(alice)
                .build();
        archivedTask.setId(UUID.randomUUID());
        archivedTask.setCreatedAt(now.minus(48, ChronoUnit.HOURS));

        when(projectRepository.findAllByWorkspaceIdWithLead(wsId)).thenReturn(List.of(activeProj, archivedProj));
        when(taskRepository.findAllForWorkspaceAnalytics(wsId))
                .thenReturn(List.of(doneTask, overdueTask, archivedTask));
        when(memberRepository.findAllByWorkspaceIdWithUser(wsId))
                .thenReturn(List.of(WorkspaceMember.builder().workspace(ws).user(alice).role(WorkspaceRole.OWNER).build()));
        when(milestoneRepository.findUpcomingByWorkspace(eq(wsId), any(), any())).thenReturn(List.of());

        AnalyticsFilter filter = AnalyticsFilter.builder().includeArchived(false).build();
        AnalyticsDtos.AnalyticsOverviewResponse overview =
                analyticsService.getOverview(wsId, userId, filter);

        assertThat(overview.getTasks().getTotalTasks()).isEqualTo(2);
        assertThat(overview.getTasks().getCompletedTasks()).isEqualTo(1);
        assertThat(overview.getTasks().getOverdueTasks()).isEqualTo(1);
        assertThat(overview.getTasks().getUnassignedTasks()).isEqualTo(1);
        assertThat(overview.getTasks().getCompletionRatePercent()).isEqualTo(50.0);
        assertThat(overview.getTrends().getAverageCompletionHours()).isEqualTo(12.0);
        assertThat(overview.getProjects().getActiveProjects()).isEqualTo(1);
        assertThat(overview.getWorkload().getMembers()).hasSize(1);
        assertThat(overview.getWorkload().getMembers().get(0).getCompletedTasks()).isEqualTo(1);

        // Verify OWASP CSV injection neutralization
        String csv = csvExportService.exportTaskReportCsv(
                wsId, userId, filter, CsvExportService.TaskReportType.ALL);
        assertThat(csv).contains("\"'=HYPERLINK(\"\"http://evil\"\")\"");
        assertThat(csv).contains("\"'+cmd|' /C calc'!A0\"");
        assertThat(csv).contains("\"'=Alice+Admin\"");

        // Zero-denominator safety on empty project filter
        when(taskRepository.findAllForWorkspaceAnalytics(wsId)).thenReturn(List.of());
        AnalyticsDtos.TaskAnalyticsResponse emptyTasks =
                analyticsService.getTaskAnalytics(wsId, userId, filter);
        assertThat(emptyTasks.getCompletionRatePercent()).isEqualTo(0.0);
    }
}
