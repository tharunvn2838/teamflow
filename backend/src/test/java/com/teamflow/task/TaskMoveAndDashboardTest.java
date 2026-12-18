package com.teamflow.task;

import com.teamflow.project.Project;
import com.teamflow.project.ProjectRepository;
import com.teamflow.project.ProjectService;
import com.teamflow.user.User;
import com.teamflow.workspace.DashboardService;
import com.teamflow.workspace.DashboardSummaryResponse;
import com.teamflow.workspace.Workspace;
import com.teamflow.workspace.WorkspaceAuthorizationService;
import com.teamflow.workspace.WorkspaceMember;
import com.teamflow.workspace.WorkspaceMemberRepository;
import com.teamflow.workspace.WorkspaceRepository;
import com.teamflow.workspace.WorkspaceRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskMoveAndDashboardTest {

    @Mock
    private TaskRepository taskRepository;
    @Mock
    private ProjectRepository projectRepository;
    @Mock
    private LabelRepository labelRepository;
    @Mock
    private TaskLabelRepository taskLabelRepository;
    @Mock
    private SubtaskRepository subtaskRepository;
    @Mock
    private WorkspaceRepository workspaceRepository;
    @Mock
    private WorkspaceMemberRepository workspaceMemberRepository;
    @Mock
    private ProjectService projectService;

    private TaskService taskService;
    private DashboardService dashboardService;

    @BeforeEach
    void setUp() {
        WorkspaceAuthorizationService authService =
                new WorkspaceAuthorizationService(workspaceRepository, workspaceMemberRepository);
        taskService = new TaskService(
                taskRepository,
                projectRepository,
                labelRepository,
                taskLabelRepository,
                subtaskRepository,
                workspaceMemberRepository,
                authService);
        dashboardService = new DashboardService(
                authService,
                projectRepository,
                projectService,
                taskRepository,
                taskService);
    }

    @Test
    void moveTaskComputesMidpointPositionHandlesVersionConflictAndBlocksViewer() {
        User memberUser = User.builder().email("m@teamflow.dev").passwordHash("h").fullName("M").active(true).build();
        memberUser.setId(UUID.randomUUID());
        User viewerUser = User.builder().email("v@teamflow.dev").passwordHash("h").fullName("V").active(true).build();
        viewerUser.setId(UUID.randomUUID());
        Workspace ws = Workspace.builder().name("WS").slug("ws").owner(memberUser).build();
        ws.setId(UUID.randomUUID());
        Project project = Project.builder().workspace(ws).projectKey("KAN").name("Kanban").createdBy(memberUser).build();
        project.setId(UUID.randomUUID());

        Task t1 = Task.builder().workspace(ws).project(project).taskKey("KAN-1").title("First")
                .status(TaskStatus.IN_PROGRESS).position(1000.0).creator(memberUser).build();
        t1.setId(UUID.randomUUID());
        Task t2 = Task.builder().workspace(ws).project(project).taskKey("KAN-2").title("Second")
                .status(TaskStatus.IN_PROGRESS).position(2000.0).creator(memberUser).build();
        t2.setId(UUID.randomUUID());
        Task moving = Task.builder().workspace(ws).project(project).taskKey("KAN-3").title("Moving")
                .status(TaskStatus.TODO).position(1000.0).creator(memberUser).version(3L).build();
        moving.setId(UUID.randomUUID());

        WorkspaceMember member = WorkspaceMember.builder()
                .id(UUID.randomUUID()).workspace(ws).user(memberUser).role(WorkspaceRole.MEMBER).build();
        WorkspaceMember viewer = WorkspaceMember.builder()
                .id(UUID.randomUUID()).workspace(ws).user(viewerUser).role(WorkspaceRole.VIEWER).build();

        when(taskRepository.findByIdWithDetails(moving.getId())).thenReturn(Optional.of(moving));
        when(workspaceRepository.existsById(ws.getId())).thenReturn(true);
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(ws.getId(), viewerUser.getId()))
                .thenReturn(Optional.of(viewer));
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(ws.getId(), memberUser.getId()))
                .thenReturn(Optional.of(member));

        MoveTaskRequest moveReq = new MoveTaskRequest();
        moveReq.setTargetStatus(TaskStatus.IN_PROGRESS);
        moveReq.setTargetIndex(1);
        moveReq.setVersion(3L);

        // VIEWER cannot move tasks
        assertThatThrownBy(() -> taskService.moveTask(moving.getId(), viewerUser.getId(), moveReq))
                .isInstanceOf(AccessDeniedException.class);

        // Stale version fails with OptimisticLockingFailure
        MoveTaskRequest staleReq = new MoveTaskRequest();
        staleReq.setTargetStatus(TaskStatus.IN_PROGRESS);
        staleReq.setTargetIndex(1);
        staleReq.setVersion(1L);
        assertThatThrownBy(() -> taskService.moveTask(moving.getId(), memberUser.getId(), staleReq))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);

        // Valid midpoint placement between 1000.0 and 2000.0 -> 1500.0
        when(projectRepository.findByIdForUpdate(project.getId())).thenReturn(Optional.of(project));
        when(taskRepository.findColumnSiblingsForMove(project.getId(), TaskStatus.IN_PROGRESS, moving.getId()))
                .thenReturn(List.of(t1, t2));
        when(taskRepository.save(any(Task.class))).thenAnswer(inv -> inv.getArgument(0));
        when(taskLabelRepository.findAllByTaskIdWithLabel(moving.getId())).thenReturn(List.of());
        when(subtaskRepository.countProgressByTaskIds(List.of(moving.getId()))).thenReturn(List.of());

        TaskResponse moved = taskService.moveTask(moving.getId(), memberUser.getId(), moveReq);
        assertThat(moved.getStatus()).isEqualTo(TaskStatus.IN_PROGRESS);
        assertThat(moved.getPosition()).isEqualTo(1500.0);
    }

    @Test
    void dashboardServiceAggregatesRealWorkspaceQueries() {
        User user = User.builder().email("u@teamflow.dev").passwordHash("h").fullName("U").active(true).build();
        user.setId(UUID.randomUUID());
        Workspace ws = Workspace.builder().name("WS").slug("ws").owner(user).build();
        ws.setId(UUID.randomUUID());
        WorkspaceMember member = WorkspaceMember.builder()
                .id(UUID.randomUUID()).workspace(ws).user(user).role(WorkspaceRole.VIEWER).build();

        when(workspaceRepository.existsById(ws.getId())).thenReturn(true);
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(ws.getId(), user.getId()))
                .thenReturn(Optional.of(member));
        when(projectRepository.countByWorkspaceIdAndStatusNot(ws.getId(), com.teamflow.project.ProjectStatus.ARCHIVED))
                .thenReturn(2L);
        when(taskRepository.countByWorkspaceId(ws.getId())).thenReturn(10L);
        when(taskRepository.countByWorkspaceIdAndAssigneeId(ws.getId(), user.getId())).thenReturn(4L);
        when(taskRepository.countByWorkspaceIdAndStatus(ws.getId(), TaskStatus.DONE)).thenReturn(3L);
        when(taskRepository.countOverdueByWorkspaceId(eq(ws.getId()), any(LocalDate.class))).thenReturn(1L);
        when(projectService.listProjects(ws.getId(), user.getId(), false)).thenReturn(List.of());
        when(taskRepository.findUpcomingDeadlines(eq(ws.getId()), any(LocalDate.class), any(LocalDate.class), any(Pageable.class)))
                .thenReturn(List.of());
        when(taskRepository.findRecentlyUpdated(eq(ws.getId()), any(Pageable.class))).thenReturn(List.of());

        DashboardSummaryResponse summary = dashboardService.getWorkspaceSummary(ws.getId(), user.getId());

        assertThat(summary.getActiveProjects()).isEqualTo(2L);
        assertThat(summary.getTotalTasks()).isEqualTo(10L);
        assertThat(summary.getAssignedToMe()).isEqualTo(4L);
        assertThat(summary.getCompletedTasks()).isEqualTo(3L);
        assertThat(summary.getOverdueTasks()).isEqualTo(1L);
    }
}
