package com.teamflow.task;

import com.teamflow.common.dto.PageResponse;
import com.teamflow.common.exception.BusinessException;
import com.teamflow.common.exception.ResourceNotFoundException;
import com.teamflow.notification.CollaborationNotifier;
import com.teamflow.project.AddProjectMemberRequest;
import com.teamflow.project.Project;
import com.teamflow.project.ProjectMember;
import com.teamflow.project.ProjectMemberRepository;
import com.teamflow.project.ProjectMemberResponse;
import com.teamflow.project.ProjectRepository;
import com.teamflow.project.ProjectResponse;
import com.teamflow.project.ProjectService;
import com.teamflow.project.ProjectStatus;
import com.teamflow.project.UpdateProjectRequest;
import com.teamflow.user.User;
import com.teamflow.user.UserRepository;
import com.teamflow.workspace.Workspace;
import com.teamflow.workspace.WorkspaceAuditService;
import com.teamflow.workspace.WorkspaceAuthorizationService;
import com.teamflow.workspace.WorkspaceMember;
import com.teamflow.workspace.WorkspaceMemberRepository;
import com.teamflow.workspace.WorkspacePermission;
import com.teamflow.workspace.WorkspaceRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskAndProjectBusinessFullTest {

    @Mock private ProjectRepository projectRepository;
    @Mock private ProjectMemberRepository projectMemberRepository;
    @Mock private TaskRepository taskRepository;
    @Mock private SubtaskRepository subtaskRepository;
    @Mock private TaskLabelRepository taskLabelRepository;
    @Mock private LabelRepository labelRepository;
    @Mock private WorkspaceMemberRepository workspaceMemberRepository;
    @Mock private UserRepository userRepository;
    @Mock private WorkspaceAuthorizationService authorizationService;
    @Mock private WorkspaceAuditService auditService;
    @Mock private CollaborationNotifier collaborationNotifier;

    @Test
    @SuppressWarnings("unchecked")
    void coversTaskUpdateOptimisticLockDueDateAssignedToMeAndDeletion() {
        TaskService taskService = new TaskService(
                taskRepository, projectRepository, labelRepository, taskLabelRepository,
                subtaskRepository, workspaceMemberRepository, authorizationService);
        ReflectionTestUtils.setField(taskService, "collaborationNotifier", collaborationNotifier);

        UUID wsId = UUID.randomUUID();
        UUID projId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();

        Workspace ws = Workspace.builder().name("Acme").slug("acme").build();
        ReflectionTestUtils.setField(ws, "id", wsId);
        Project project = Project.builder().workspace(ws).projectKey("CORE").name("Core").build();
        ReflectionTestUtils.setField(project, "id", projId);
        User actor = User.builder().email("alex@teamflow.local").fullName("Alex").passwordHash("h").build();
        ReflectionTestUtils.setField(actor, "id", actorId);
        WorkspaceMember member = WorkspaceMember.builder().workspace(ws).user(actor).role(WorkspaceRole.MEMBER).build();

        Task task = Task.builder()
                .workspace(ws).project(project).taskKey("CORE-1").title("Old Title")
                .status(TaskStatus.TODO).priority(TaskPriority.LOW).creator(actor).version(1L).build();
        ReflectionTestUtils.setField(task, "id", taskId);

        when(taskRepository.findByIdWithDetails(taskId)).thenReturn(Optional.of(task));
        when(authorizationService.requirePermission(wsId, actorId, WorkspacePermission.TASK_WRITE)).thenReturn(member);
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(wsId, actorId)).thenReturn(Optional.of(member));
        when(taskRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // Optimistic lock mismatch rejected with ObjectOptimisticLockingFailureException (mapped to 409)
        UpdateTaskRequest staleReq = new UpdateTaskRequest();
        staleReq.setTitle("New");
        staleReq.setStatus(TaskStatus.IN_PROGRESS);
        staleReq.setPriority(TaskPriority.HIGH);
        staleReq.setVersion(0L);
        assertThatThrownBy(() -> taskService.updateTask(taskId, actorId, staleReq))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);

        // Valid update with labels & completion timestamp transition
        UUID labelId = UUID.randomUUID();
        Label label = Label.builder().workspace(ws).name("Backend").color("#4f46e5").build();
        ReflectionTestUtils.setField(label, "id", labelId);
        when(labelRepository.findAllByIdInAndWorkspaceId(any(), eq(wsId))).thenReturn(List.of(label));

        UpdateTaskRequest validReq = new UpdateTaskRequest();
        validReq.setTitle("Updated Task Title");
        validReq.setDescription("Details");
        validReq.setStatus(TaskStatus.DONE);
        validReq.setPriority(TaskPriority.URGENT);
        validReq.setAssigneeId(actorId);
        validReq.setDueDate(LocalDate.now().plusDays(3));
        validReq.setEstimatedMinutes(90);
        validReq.setLabelIds(List.of(labelId));
        validReq.setVersion(1L);

        TaskResponse updated = taskService.updateTask(taskId, actorId, validReq);
        assertThat(updated.getTitle()).isEqualTo("Updated Task Title");
        assertThat(updated.getStatus()).isEqualTo(TaskStatus.DONE);
        assertThat(updated.getCompletedAt()).isNotNull();

        // Update due date & list assigned-to-me with membership filtering
        UpdateTaskDueDateRequest dueReq = new UpdateTaskDueDateRequest();
        dueReq.setDueDate(LocalDate.now().plusDays(5));
        assertThat(taskService.updateTaskDueDate(taskId, actorId, dueReq).getDueDate()).isEqualTo(dueReq.getDueDate());

        when(workspaceMemberRepository.findAllByUserIdWithWorkspace(actorId)).thenReturn(List.of(member));
        when(taskRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(task), PageRequest.of(0, 20), 1));
        PageResponse<TaskResponse> myTasks = taskService.listAssignedToMe(
                actorId, null, "Updated", TaskStatus.DONE, TaskPriority.URGENT,
                LocalDate.now().minusDays(1), LocalDate.now().plusDays(10), 0, 20, "priority", "desc");
        assertThat(myTasks.getItems()).hasSize(1);

        // Unassigned empty workspace membership short-circuits cleanly
        UUID noWsUser = UUID.randomUUID();
        when(workspaceMemberRepository.findAllByUserIdWithWorkspace(noWsUser)).thenReturn(List.of());
        assertThat(taskService.listAssignedToMe(noWsUser, null, null, null, null, null, null, 0, 20, null, null).getItems())
                .isEmpty();

        taskService.deleteTask(taskId, actorId);
        verify(taskRepository).delete(task);
    }

    @Test
    void coversProjectUpdateArchiveRestoreDeleteAndMembershipGuards() {
        ProjectService projectService = new ProjectService(
                projectRepository, projectMemberRepository, taskRepository,
                workspaceMemberRepository, userRepository, authorizationService, auditService);
        ReflectionTestUtils.setField(projectService, "collaborationNotifier", collaborationNotifier);

        UUID wsId = UUID.randomUUID();
        UUID projId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        Workspace ws = Workspace.builder().name("Acme").slug("acme").build();
        ReflectionTestUtils.setField(ws, "id", wsId);
        User actor = User.builder().email("admin@teamflow.local").fullName("Priya").passwordHash("h").build();
        ReflectionTestUtils.setField(actor, "id", actorId);
        WorkspaceMember admin = WorkspaceMember.builder().workspace(ws).user(actor).role(WorkspaceRole.ADMIN).build();

        Project project = Project.builder()
                .workspace(ws).projectKey("CORE").name("Core").status(ProjectStatus.ACTIVE).createdBy(actor).build();
        ReflectionTestUtils.setField(project, "id", projId);

        when(authorizationService.requirePermission(wsId, actorId, WorkspacePermission.PROJECT_MANAGE)).thenReturn(admin);
        when(authorizationService.requirePermission(wsId, actorId, WorkspacePermission.WORKSPACE_READ)).thenReturn(admin);
        when(projectRepository.findByIdAndWorkspaceIdWithDetails(projId, wsId)).thenReturn(Optional.of(project));
        when(projectRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(taskRepository.countStatusByProjectIds(any())).thenReturn(List.of());

        UpdateProjectRequest upReq = new UpdateProjectRequest();
        upReq.setName("Core v2");
        upReq.setDescription("Updated");
        upReq.setStatus(ProjectStatus.ON_HOLD);
        upReq.setPriority(TaskPriority.HIGH);
        ProjectResponse upRes = projectService.updateProject(wsId, projId, actorId, upReq);
        assertThat(upRes.getName()).isEqualTo("Core v2");

        assertThat(projectService.archiveProject(wsId, projId, actorId).getStatus()).isEqualTo(ProjectStatus.ARCHIVED);
        assertThat(projectService.restoreProject(wsId, projId, actorId).getStatus()).isEqualTo(ProjectStatus.ACTIVE);

        // Add project member validates workspace membership & duplicate membership
        UUID memberId = UUID.randomUUID();
        AddProjectMemberRequest addReq = new AddProjectMemberRequest();
        addReq.setUserId(memberId);
        when(workspaceMemberRepository.existsByWorkspaceIdAndUserId(wsId, memberId)).thenReturn(false);
        assertThatThrownBy(() -> projectService.addProjectMember(wsId, projId, actorId, addReq))
                .isInstanceOf(BusinessException.class)
                .extracting("status").isEqualTo(HttpStatus.BAD_REQUEST);

        when(workspaceMemberRepository.existsByWorkspaceIdAndUserId(wsId, memberId)).thenReturn(true);
        when(projectMemberRepository.existsByProjectIdAndUserId(projId, memberId)).thenReturn(true);
        assertThatThrownBy(() -> projectService.addProjectMember(wsId, projId, actorId, addReq))
                .isInstanceOf(BusinessException.class)
                .extracting("status").isEqualTo(HttpStatus.CONFLICT);

        when(projectMemberRepository.existsByProjectIdAndUserId(projId, memberId)).thenReturn(false);
        User memberUser = User.builder().email("m@teamflow.local").fullName("Sam").passwordHash("h").build();
        ReflectionTestUtils.setField(memberUser, "id", memberId);
        when(userRepository.findById(memberId)).thenReturn(Optional.of(memberUser));
        when(projectMemberRepository.save(any())).thenAnswer(inv -> {
            ProjectMember pm = inv.getArgument(0);
            ReflectionTestUtils.setField(pm, "id", UUID.randomUUID());
            return pm;
        });
        ProjectMemberResponse added = projectService.addProjectMember(wsId, projId, actorId, addReq);
        assertThat(added.getFullName()).isEqualTo("Sam");

        when(projectMemberRepository.findAllByProjectIdAndWorkspaceId(projId, wsId)).thenReturn(List.of());
        assertThat(projectService.listProjectMembers(wsId, projId, actorId)).isEmpty();

        projectService.deleteProject(wsId, projId, actorId);
        verify(projectRepository).delete(project);

        when(projectRepository.findByIdAndWorkspaceIdWithDetails(projId, wsId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> projectService.getProject(wsId, projId, actorId))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
