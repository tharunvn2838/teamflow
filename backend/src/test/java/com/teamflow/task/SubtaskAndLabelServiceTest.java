package com.teamflow.task;

import com.teamflow.common.exception.BusinessException;
import com.teamflow.common.exception.ResourceNotFoundException;
import com.teamflow.project.Project;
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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SubtaskAndLabelServiceTest {

    @Mock
    private LabelRepository labelRepository;
    @Mock
    private SubtaskRepository subtaskRepository;
    @Mock
    private TaskRepository taskRepository;
    @Mock
    private WorkspaceRepository workspaceRepository;
    @Mock
    private WorkspaceMemberRepository workspaceMemberRepository;

    private LabelService labelService;
    private SubtaskService subtaskService;

    @BeforeEach
    void setUp() {
        WorkspaceAuthorizationService authService =
                new WorkspaceAuthorizationService(workspaceRepository, workspaceMemberRepository);
        labelService = new LabelService(labelRepository, authService);
        subtaskService = new SubtaskService(subtaskRepository, taskRepository, authService);
    }

    @Test
    void labelRejectsDuplicateNameAndCrossWorkspaceId() {
        User user = User.builder().email("m@teamflow.dev").passwordHash("h").fullName("M").active(true).build();
        user.setId(UUID.randomUUID());
        Workspace ws = Workspace.builder().name("WS").slug("ws").owner(user).build();
        ws.setId(UUID.randomUUID());
        WorkspaceMember member = WorkspaceMember.builder()
                .id(UUID.randomUUID()).workspace(ws).user(user).role(WorkspaceRole.MEMBER).build();

        when(workspaceRepository.existsById(ws.getId())).thenReturn(true);
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(ws.getId(), user.getId()))
                .thenReturn(Optional.of(member));
        when(labelRepository.existsByWorkspaceIdAndNameIgnoreCase(ws.getId(), "Bug")).thenReturn(true);

        LabelRequest req = new LabelRequest();
        req.setName("Bug");
        req.setColor("#ef4444");

        assertThatThrownBy(() -> labelService.createLabel(ws.getId(), user.getId(), req))
                .isInstanceOf(BusinessException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.CONFLICT);

        UUID otherLabelId = UUID.randomUUID();
        when(labelRepository.findByIdAndWorkspaceId(otherLabelId, ws.getId())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> labelService.updateLabel(ws.getId(), otherLabelId, user.getId(), req))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void subtaskCreationCompletionAndReorderValidateTaskOwnership() {
        User user = User.builder().email("m@teamflow.dev").passwordHash("h").fullName("M").active(true).build();
        user.setId(UUID.randomUUID());
        Workspace ws = Workspace.builder().name("WS").slug("ws").owner(user).build();
        ws.setId(UUID.randomUUID());
        WorkspaceMember member = WorkspaceMember.builder()
                .id(UUID.randomUUID()).workspace(ws).user(user).role(WorkspaceRole.MEMBER).build();
        Project project = Project.builder().workspace(ws).projectKey("APP").name("App").createdBy(user).build();
        project.setId(UUID.randomUUID());
        Task task = Task.builder().workspace(ws).project(project).taskKey("APP-1").title("T").creator(user).build();
        task.setId(UUID.randomUUID());

        when(taskRepository.findByIdWithDetails(task.getId())).thenReturn(Optional.of(task));
        when(workspaceRepository.existsById(ws.getId())).thenReturn(true);
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(ws.getId(), user.getId()))
                .thenReturn(Optional.of(member));
        when(subtaskRepository.findMaxPositionByTaskId(task.getId())).thenReturn(0);
        when(subtaskRepository.save(any(Subtask.class))).thenAnswer(inv -> {
            Subtask s = inv.getArgument(0);
            if (s.getId() == null) s.setId(UUID.randomUUID());
            return s;
        });

        CreateSubtaskRequest createReq = new CreateSubtaskRequest();
        createReq.setTitle("Write unit tests");
        SubtaskResponse created = subtaskService.createSubtask(task.getId(), user.getId(), createReq);
        assertThat(created.getPosition()).isEqualTo(1);
        assertThat(created.isCompleted()).isFalse();

        // Cross-task subtask update yields 404
        UUID unrelatedSubtaskId = UUID.randomUUID();
        when(subtaskRepository.findByIdAndTaskIdAndWorkspaceId(unrelatedSubtaskId, task.getId(), ws.getId()))
                .thenReturn(Optional.empty());
        UpdateSubtaskRequest toggleReq = new UpdateSubtaskRequest();
        toggleReq.setCompleted(true);
        assertThatThrownBy(() -> subtaskService.updateSubtask(task.getId(), unrelatedSubtaskId, user.getId(), toggleReq))
                .isInstanceOf(ResourceNotFoundException.class);

        // Reorder rejects subtask from another task
        when(subtaskRepository.findAllByTaskIdOrderByPositionAscCreatedAtAsc(task.getId()))
                .thenReturn(List.of());
        ReorderSubtasksRequest reorderReq = new ReorderSubtasksRequest();
        reorderReq.setOrderedSubtaskIds(List.of(unrelatedSubtaskId));
        assertThatThrownBy(() -> subtaskService.reorderSubtasks(task.getId(), user.getId(), reorderReq))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo("INVALID_SUBTASK");
    }
}
