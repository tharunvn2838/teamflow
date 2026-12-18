package com.teamflow.activity;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.teamflow.common.dto.PageResponse;
import com.teamflow.common.exception.ResourceNotFoundException;
import com.teamflow.config.DemoDataSeeder;
import com.teamflow.project.Project;
import com.teamflow.project.ProjectMemberRepository;
import com.teamflow.project.ProjectMilestoneRepository;
import com.teamflow.project.ProjectRepository;
import com.teamflow.task.LabelRepository;
import com.teamflow.task.SubtaskRepository;
import com.teamflow.task.Task;
import com.teamflow.task.TaskLabelRepository;
import com.teamflow.task.TaskRepository;
import com.teamflow.comment.TaskCommentRepository;
import com.teamflow.user.User;
import com.teamflow.user.UserRepository;
import com.teamflow.workspace.Workspace;
import com.teamflow.workspace.WorkspaceAuthorizationService;
import com.teamflow.workspace.WorkspaceMemberRepository;
import com.teamflow.workspace.WorkspacePermission;
import com.teamflow.workspace.WorkspaceRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ActivityAndDemoSeederTest {

    @Mock private ActivityEventRepository activityEventRepository;
    @Mock private WorkspaceAuthorizationService authorizationService;
    @Mock private ProjectRepository projectRepository;
    @Mock private TaskRepository taskRepository;

    @Mock private UserRepository userRepository;
    @Mock private WorkspaceRepository workspaceRepository;
    @Mock private WorkspaceMemberRepository workspaceMemberRepository;
    @Mock private ProjectMemberRepository projectMemberRepository;
    @Mock private ProjectMilestoneRepository milestoneRepository;
    @Mock private LabelRepository labelRepository;
    @Mock private TaskLabelRepository taskLabelRepository;
    @Mock private SubtaskRepository subtaskRepository;
    @Mock private TaskCommentRepository commentRepository;
    @Mock private PasswordEncoder passwordEncoder;

    @Test
    void recordsTruncatedDescriptionAndServesScopedActivityFeeds() {
        ActivityEventService service = new ActivityEventService(
                activityEventRepository, authorizationService, projectRepository, taskRepository, new ObjectMapper());

        Workspace ws = Workspace.builder().name("Acme").slug("acme").build();
        UUID wsId = UUID.randomUUID();
        ReflectionTestUtils.setField(ws, "id", wsId);
        User actor = User.builder().email("a@teamflow.local").fullName("Alex").passwordHash("hash").build();
        UUID actorId = UUID.randomUUID();
        ReflectionTestUtils.setField(actor, "id", actorId);
        UUID projectId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();

        String veryLong = "X".repeat(600);
        service.record(ws, projectId, taskId, actor, "TASK_UPDATED", "TASK", taskId, veryLong, Map.of("k", "v"));

        ArgumentCaptor<ActivityEvent> captor = ArgumentCaptor.forClass(ActivityEvent.class);
        verify(activityEventRepository).save(captor.capture());
        assertThat(captor.getValue().getDescription()).hasSize(500).endsWith("...");
        assertThat(captor.getValue().getMetadataJson()).contains("\"k\":\"v\"");

        ActivityEvent stored = captor.getValue();
        ReflectionTestUtils.setField(stored, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(stored, "createdAt", Instant.now());

        when(activityEventRepository.findByWorkspaceId(eq(wsId), eq("TASK_UPDATED"), any()))
                .thenReturn(new PageImpl<>(List.of(stored), PageRequest.of(0, 20), 1));
        PageResponse<ActivityEventResponse> wsFeed =
                service.getWorkspaceActivity(wsId, actorId, " TASK_UPDATED ", 0, 500);
        verify(authorizationService).requirePermission(wsId, actorId, WorkspacePermission.WORKSPACE_READ);
        assertThat(wsFeed.getItems()).hasSize(1);
        assertThat(wsFeed.getItems().get(0).getActorName()).isEqualTo("Alex");

        Project project = Project.builder().workspace(ws).projectKey("CORE").name("Core").build();
        ReflectionTestUtils.setField(project, "id", projectId);
        when(projectRepository.findByIdWithWorkspace(projectId)).thenReturn(Optional.of(project));
        when(activityEventRepository.findByProjectId(eq(projectId), eq(null), any()))
                .thenReturn(new PageImpl<>(List.of(stored)));
        assertThat(service.getProjectActivity(projectId, actorId, "  ", 0, 10).getItems()).hasSize(1);

        Task task = Task.builder().workspace(ws).project(project).taskKey("CORE-1").title("T").creator(actor).build();
        ReflectionTestUtils.setField(task, "id", taskId);
        when(taskRepository.findByIdWithDetails(taskId)).thenReturn(Optional.of(task));
        when(activityEventRepository.findByTaskId(eq(taskId), eq(null), any()))
                .thenReturn(new PageImpl<>(List.of(stored)));
        assertThat(service.getTaskActivity(taskId, actorId, null, 0, 10).getItems()).hasSize(1);

        when(taskRepository.findByIdWithDetails(any())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getTaskActivity(UUID.randomUUID(), actorId, null, 0, 10))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void demoSeederIsIdempotentWhenWorkspaceAlreadyExists() {
        ActivityEventService activityService = new ActivityEventService(
                activityEventRepository, authorizationService, projectRepository, taskRepository, new ObjectMapper());
        DemoDataSeeder seeder = new DemoDataSeeder(
                userRepository, workspaceRepository, workspaceMemberRepository,
                projectRepository, projectMemberRepository, milestoneRepository,
                labelRepository, taskRepository, taskLabelRepository,
                subtaskRepository, commentRepository, activityService, passwordEncoder);
        ReflectionTestUtils.setField(seeder, "demoSeedPassword", "DemoFlow!2026");

        when(workspaceRepository.existsBySlug("acme-product-engineering")).thenReturn(true);
        seeder.run(new DefaultApplicationArguments());

        verify(userRepository, never()).save(any());
        verify(workspaceRepository, never()).save(any());
    }
}
