package com.teamflow.task;

import com.teamflow.common.dto.PageResponse;
import com.teamflow.common.exception.BusinessException;
import com.teamflow.project.Project;
import com.teamflow.project.ProjectRepository;
import com.teamflow.project.ProjectStatus;
import com.teamflow.user.User;
import com.teamflow.workspace.Workspace;
import com.teamflow.workspace.WorkspaceAuthorizationService;
import com.teamflow.workspace.WorkspaceMember;
import com.teamflow.workspace.WorkspaceMemberRepository;
import com.teamflow.workspace.WorkspaceRepository;
import com.teamflow.workspace.WorkspaceRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskServiceTest {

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

    private TaskService taskService;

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
    }

    @Test
    void createTaskGeneratesSequentialKeyAndRejectsArchivedOrOutsiderAssignee() {
        User memberUser = buildUser("member@teamflow.dev", "Member");
        Workspace ws = buildWorkspace(memberUser);
        WorkspaceMember member = WorkspaceMember.builder()
                .id(UUID.randomUUID()).workspace(ws).user(memberUser).role(WorkspaceRole.MEMBER).build();
        Project project = Project.builder()
                .workspace(ws).projectKey("APP").name("App").status(ProjectStatus.ACTIVE)
                .nextTaskNumber(4).createdBy(memberUser).build();
        project.setId(UUID.randomUUID());

        when(projectRepository.findByIdForUpdate(project.getId())).thenReturn(Optional.of(project));
        when(workspaceRepository.existsById(ws.getId())).thenReturn(true);
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(ws.getId(), memberUser.getId()))
                .thenReturn(Optional.of(member));
        when(taskRepository.save(any(Task.class))).thenAnswer(inv -> {
            Task t = inv.getArgument(0);
            t.setId(UUID.randomUUID());
            return t;
        });

        CreateTaskRequest req = new CreateTaskRequest();
        req.setTitle("Implement server pagination");
        req.setPriority(TaskPriority.HIGH);
        req.setAssigneeId(memberUser.getId());
        req.setDueDate(LocalDate.now().minusDays(1));

        TaskResponse res = taskService.createTask(project.getId(), memberUser.getId(), req);

        assertThat(res.getTaskKey()).isEqualTo("APP-4");
        assertThat(project.getNextTaskNumber()).isEqualTo(5);
        assertThat(res.isOverdue()).isTrue();

        // Outsider assignee rejected
        UUID outsiderId = UUID.randomUUID();
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(ws.getId(), outsiderId))
                .thenReturn(Optional.empty());
        req.setAssigneeId(outsiderId);
        assertThatThrownBy(() -> taskService.createTask(project.getId(), memberUser.getId(), req))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo("INVALID_ASSIGNEE");

        // Archived project rejected
        project.setStatus(ProjectStatus.ARCHIVED);
        req.setAssigneeId(null);
        assertThatThrownBy(() -> taskService.createTask(project.getId(), memberUser.getId(), req))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo("PROJECT_ARCHIVED");
    }

    @Test
    void viewerCannotModifyTasksAndStatusSetsCompletedTimestamp() {
        User viewerUser = buildUser("viewer@teamflow.dev", "Viewer");
        User memberUser = buildUser("member@teamflow.dev", "Member");
        Workspace ws = buildWorkspace(memberUser);
        Project project = Project.builder()
                .workspace(ws).projectKey("APP").name("App").createdBy(memberUser).build();
        project.setId(UUID.randomUUID());

        Task task = Task.builder()
                .workspace(ws).project(project).taskKey("APP-1").title("Fix bug")
                .status(TaskStatus.TODO).priority(TaskPriority.MEDIUM).creator(memberUser).version(2L).build();
        task.setId(UUID.randomUUID());

        WorkspaceMember viewer = WorkspaceMember.builder()
                .id(UUID.randomUUID()).workspace(ws).user(viewerUser).role(WorkspaceRole.VIEWER).build();
        WorkspaceMember member = WorkspaceMember.builder()
                .id(UUID.randomUUID()).workspace(ws).user(memberUser).role(WorkspaceRole.MEMBER).build();

        when(taskRepository.findByIdWithDetails(task.getId())).thenReturn(Optional.of(task));
        when(workspaceRepository.existsById(ws.getId())).thenReturn(true);
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(ws.getId(), viewerUser.getId()))
                .thenReturn(Optional.of(viewer));
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(ws.getId(), memberUser.getId()))
                .thenReturn(Optional.of(member));

        UpdateTaskStatusRequest doneReq = new UpdateTaskStatusRequest();
        doneReq.setStatus(TaskStatus.DONE);

        assertThatThrownBy(() -> taskService.updateTaskStatus(task.getId(), viewerUser.getId(), doneReq))
                .isInstanceOf(AccessDeniedException.class);

        when(taskRepository.save(any(Task.class))).thenAnswer(inv -> inv.getArgument(0));
        when(taskLabelRepository.findAllByTaskIdWithLabel(task.getId())).thenReturn(List.of());
        when(subtaskRepository.countProgressByTaskIds(List.of(task.getId()))).thenReturn(List.of());

        TaskResponse completed = taskService.updateTaskStatus(task.getId(), memberUser.getId(), doneReq);
        assertThat(completed.getStatus()).isEqualTo(TaskStatus.DONE);
        assertThat(completed.getCompletedAt()).isNotNull();

        // Stale optimistic lock version rejected
        UpdateTaskRequest staleReq = new UpdateTaskRequest();
        staleReq.setTitle("Updated");
        staleReq.setStatus(TaskStatus.DONE);
        staleReq.setPriority(TaskPriority.LOW);
        staleReq.setVersion(1L);
        assertThatThrownBy(() -> taskService.updateTask(task.getId(), memberUser.getId(), staleReq))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void paginationClampsMaxSizeToOneHundred() {
        User user = buildUser("u@teamflow.dev", "User");
        Workspace ws = buildWorkspace(user);
        WorkspaceMember member = WorkspaceMember.builder()
                .id(UUID.randomUUID()).workspace(ws).user(user).role(WorkspaceRole.VIEWER).build();

        when(workspaceRepository.existsById(ws.getId())).thenReturn(true);
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(ws.getId(), user.getId()))
                .thenReturn(Optional.of(member));
        when(taskRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        PageResponse<TaskResponse> page = taskService.listWorkspaceTasks(
                ws.getId(), user.getId(), null, null, null, null, null, null,
                null, null, null, 0, 500, "priority", "desc");

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(taskRepository).findAll(any(Specification.class), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getPageSize()).isEqualTo(TaskService.MAX_PAGE_SIZE);
        assertThat(page.getItems()).isEmpty();
    }

    private User buildUser(String email, String name) {
        User u = User.builder().email(email).passwordHash("h").fullName(name).active(true).build();
        u.setId(UUID.randomUUID());
        return u;
    }

    private Workspace buildWorkspace(User owner) {
        Workspace ws = Workspace.builder().name("WS").slug("ws").owner(owner).build();
        ws.setId(UUID.randomUUID());
        return ws;
    }
}
