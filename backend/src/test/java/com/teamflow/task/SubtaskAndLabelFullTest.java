package com.teamflow.task;

import com.teamflow.common.exception.BusinessException;
import com.teamflow.common.exception.ResourceNotFoundException;
import com.teamflow.notification.CollaborationNotifier;
import com.teamflow.project.Project;
import com.teamflow.user.User;
import com.teamflow.workspace.Workspace;
import com.teamflow.workspace.WorkspaceAuthorizationService;
import com.teamflow.workspace.WorkspaceMember;
import com.teamflow.workspace.WorkspacePermission;
import com.teamflow.workspace.WorkspaceRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SubtaskAndLabelFullTest {

    @Mock private LabelRepository labelRepository;
    @Mock private SubtaskRepository subtaskRepository;
    @Mock private TaskRepository taskRepository;
    @Mock private WorkspaceAuthorizationService authorizationService;
    @Mock private CollaborationNotifier collaborationNotifier;

    @Test
    void labelCrudPreventsDuplicatesAndEnforcesWorkspaceScope() {
        LabelService labelService = new LabelService(labelRepository, authorizationService);
        UUID wsId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID labelId = UUID.randomUUID();
        Workspace ws = Workspace.builder().name("Acme").slug("acme").build();
        ReflectionTestUtils.setField(ws, "id", wsId);
        User user = User.builder().email("a@teamflow.local").fullName("Alex").passwordHash("h").build();
        WorkspaceMember member = WorkspaceMember.builder().workspace(ws).user(user).role(WorkspaceRole.MEMBER).build();

        when(authorizationService.requirePermission(wsId, userId, WorkspacePermission.TASK_WRITE)).thenReturn(member);
        when(authorizationService.requirePermission(wsId, userId, WorkspacePermission.WORKSPACE_READ)).thenReturn(member);
        when(labelRepository.existsByWorkspaceIdAndNameIgnoreCase(wsId, "Security")).thenReturn(false);
        when(labelRepository.save(any())).thenAnswer(inv -> {
            Label l = inv.getArgument(0);
            if (l.getId() == null) ReflectionTestUtils.setField(l, "id", labelId);
            return l;
        });

        LabelRequest req = new LabelRequest();
        req.setName("Security");
        req.setColor("#dc2626");
        LabelResponse created = labelService.createLabel(wsId, userId, req);
        assertThat(created.getName()).isEqualTo("Security");

        // Duplicate create blocked
        when(labelRepository.existsByWorkspaceIdAndNameIgnoreCase(wsId, "Security")).thenReturn(true);
        assertThatThrownBy(() -> labelService.createLabel(wsId, userId, req))
                .isInstanceOf(BusinessException.class)
                .extracting("status").isEqualTo(HttpStatus.CONFLICT);

        // Update + duplicate name check + delete
        Label existing = Label.builder().workspace(ws).name("Security").color("#dc2626").build();
        ReflectionTestUtils.setField(existing, "id", labelId);
        when(labelRepository.findByIdAndWorkspaceId(labelId, wsId)).thenReturn(Optional.of(existing));
        when(labelRepository.existsByWorkspaceIdAndNameIgnoreCaseAndIdNot(wsId, "Compliance", labelId)).thenReturn(false);
        req.setName("Compliance");
        req.setColor("#16a34a");
        assertThat(labelService.updateLabel(wsId, labelId, userId, req).getName()).isEqualTo("Compliance");

        when(labelRepository.findAllByWorkspaceIdOrderByNameAsc(wsId)).thenReturn(List.of(existing));
        assertThat(labelService.listLabels(wsId, userId)).hasSize(1);

        labelService.deleteLabel(wsId, labelId, userId);
        verify(labelRepository).delete(existing);
    }

    @Test
    void subtaskUpdateReorderAndDeleteEnforceTaskWorkspaceBoundaries() {
        SubtaskService service = new SubtaskService(subtaskRepository, taskRepository, authorizationService);
        ReflectionTestUtils.setField(service, "collaborationNotifier", collaborationNotifier);

        UUID wsId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID subId1 = UUID.randomUUID();
        UUID subId2 = UUID.randomUUID();

        Workspace ws = Workspace.builder().name("Acme").slug("acme").build();
        ReflectionTestUtils.setField(ws, "id", wsId);
        Project project = Project.builder().workspace(ws).projectKey("CORE").name("Core").build();
        User actor = User.builder().email("a@teamflow.local").fullName("Alex").passwordHash("h").build();
        ReflectionTestUtils.setField(actor, "id", userId);
        WorkspaceMember member = WorkspaceMember.builder().workspace(ws).user(actor).role(WorkspaceRole.MEMBER).build();

        Task task = Task.builder().workspace(ws).project(project).taskKey("CORE-1").title("T").creator(actor).build();
        ReflectionTestUtils.setField(task, "id", taskId);

        Subtask s1 = Subtask.builder().workspace(ws).task(task).title("First").position(0).completed(false).build();
        ReflectionTestUtils.setField(s1, "id", subId1);
        Subtask s2 = Subtask.builder().workspace(ws).task(task).title("Second").position(1).completed(false).build();
        ReflectionTestUtils.setField(s2, "id", subId2);

        when(taskRepository.findByIdWithDetails(taskId)).thenReturn(Optional.of(task));
        when(authorizationService.requirePermission(wsId, userId, WorkspacePermission.TASK_WRITE)).thenReturn(member);
        when(authorizationService.requireMembership(wsId, userId)).thenReturn(member);
        when(subtaskRepository.findByIdAndTaskIdAndWorkspaceId(subId1, taskId, wsId)).thenReturn(Optional.of(s1));
        when(subtaskRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        UpdateSubtaskRequest upReq = new UpdateSubtaskRequest();
        upReq.setTitle("First Updated");
        upReq.setCompleted(true);
        upReq.setPosition(2);
        SubtaskResponse updated = service.updateSubtask(taskId, subId1, userId, upReq);
        assertThat(updated.isCompleted()).isTrue();
        assertThat(updated.getPosition()).isEqualTo(2);
        verify(collaborationNotifier).onSubtaskChange(task, actor, "SUBTASK_COMPLETED", "First Updated");

        // Reorder subtasks rejects unknown subtask IDs across tasks/workspaces
        when(subtaskRepository.findAllByTaskIdOrderByPositionAscCreatedAtAsc(taskId)).thenReturn(List.of(s1, s2));
        ReorderSubtasksRequest badOrder = new ReorderSubtasksRequest();
        badOrder.setOrderedSubtaskIds(List.of(subId1, UUID.randomUUID()));
        assertThatThrownBy(() -> service.reorderSubtasks(taskId, userId, badOrder))
                .isInstanceOf(BusinessException.class)
                .extracting("status").isEqualTo(HttpStatus.BAD_REQUEST);

        ReorderSubtasksRequest validOrder = new ReorderSubtasksRequest();
        validOrder.setOrderedSubtaskIds(List.of(subId2, subId1));
        List<SubtaskResponse> reordered = service.reorderSubtasks(taskId, userId, validOrder);
        assertThat(reordered).hasSize(2);

        service.deleteSubtask(taskId, subId1, userId);
        verify(subtaskRepository).delete(s1);

        when(subtaskRepository.findByIdAndTaskIdAndWorkspaceId(subId2, taskId, wsId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.deleteSubtask(taskId, subId2, userId))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
