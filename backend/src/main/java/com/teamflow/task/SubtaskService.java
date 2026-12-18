package com.teamflow.task;

import com.teamflow.common.exception.BusinessException;
import com.teamflow.common.exception.ResourceNotFoundException;
import com.teamflow.notification.CollaborationNotifier;
import com.teamflow.workspace.WorkspaceAuthorizationService;
import com.teamflow.workspace.WorkspaceMember;
import com.teamflow.workspace.WorkspacePermission;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Manages task subtasks with strict task-and-workspace ownership boundaries.
 */
@Service
@RequiredArgsConstructor
public class SubtaskService {

    private final SubtaskRepository subtaskRepository;
    private final TaskRepository taskRepository;
    private final WorkspaceAuthorizationService authorizationService;

    @Autowired(required = false)
    private CollaborationNotifier collaborationNotifier;

    @Transactional(readOnly = true)
    public List<SubtaskResponse> listSubtasks(UUID taskId, UUID userId) {
        Task task = findTaskWithAccess(taskId, userId, WorkspacePermission.WORKSPACE_READ);
        return subtaskRepository.findAllByTaskIdOrderByPositionAscCreatedAtAsc(task.getId()).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public SubtaskResponse createSubtask(
            UUID taskId, UUID actorUserId, CreateSubtaskRequest request) {
        Task task = findTaskWithAccess(taskId, actorUserId, WorkspacePermission.TASK_WRITE);
        int nextPos = subtaskRepository.findMaxPositionByTaskId(taskId) + 1;

        Subtask saved = subtaskRepository.save(Subtask.builder()
                .workspace(task.getWorkspace())
                .task(task)
                .title(request.getTitle().trim())
                .completed(false)
                .position(nextPos)
                .build());
        return toResponse(saved);
    }

    @Transactional
    public SubtaskResponse updateSubtask(
            UUID taskId, UUID subtaskId, UUID actorUserId, UpdateSubtaskRequest request) {
        Task task = findTaskWithAccess(taskId, actorUserId, WorkspacePermission.TASK_WRITE);
        Subtask subtask = subtaskRepository
                .findByIdAndTaskIdAndWorkspaceId(subtaskId, taskId, task.getWorkspace().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Subtask not found"));

        if (request.getTitle() != null && !request.getTitle().isBlank()) {
            subtask.setTitle(request.getTitle().trim());
        }
        if (request.getCompleted() != null) {
            subtask.setCompleted(request.getCompleted());
        }
        if (request.getPosition() != null) {
            subtask.setPosition(Math.max(0, request.getPosition()));
        }

        Subtask saved = subtaskRepository.save(subtask);
        if (collaborationNotifier != null && request.getCompleted() != null) {
            WorkspaceMember actor = authorizationService.requireMembership(task.getWorkspace().getId(), actorUserId);
            collaborationNotifier.onSubtaskChange(
                    task,
                    actor.getUser(),
                    request.getCompleted() ? "SUBTASK_COMPLETED" : "SUBTASK_REOPENED",
                    saved.getTitle());
        }
        return toResponse(saved);
    }

    @Transactional
    public List<SubtaskResponse> reorderSubtasks(
            UUID taskId, UUID actorUserId, ReorderSubtasksRequest request) {
        findTaskWithAccess(taskId, actorUserId, WorkspacePermission.TASK_WRITE);
        List<Subtask> existing = subtaskRepository.findAllByTaskIdOrderByPositionAscCreatedAtAsc(taskId);
        Map<UUID, Subtask> byId = new HashMap<>();
        for (Subtask s : existing) {
            byId.put(s.getId(), s);
        }

        List<UUID> ordered = request.getOrderedSubtaskIds();
        for (int i = 0; i < ordered.size(); i++) {
            Subtask s = byId.get(ordered.get(i));
            if (s == null) {
                throw new BusinessException(
                        "Subtask does not belong to this task",
                        HttpStatus.BAD_REQUEST,
                        "INVALID_SUBTASK");
            }
            s.setPosition(i);
        }
        subtaskRepository.saveAll(existing);
        return subtaskRepository.findAllByTaskIdOrderByPositionAscCreatedAtAsc(taskId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public void deleteSubtask(UUID taskId, UUID subtaskId, UUID actorUserId) {
        Task task = findTaskWithAccess(taskId, actorUserId, WorkspacePermission.TASK_WRITE);
        Subtask subtask = subtaskRepository
                .findByIdAndTaskIdAndWorkspaceId(subtaskId, taskId, task.getWorkspace().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Subtask not found"));
        subtaskRepository.delete(subtask);
    }

    private Task findTaskWithAccess(UUID taskId, UUID userId, WorkspacePermission permission) {
        Task task = taskRepository.findByIdWithDetails(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found"));
        authorizationService.requirePermission(task.getWorkspace().getId(), userId, permission);
        return task;
    }

    private SubtaskResponse toResponse(Subtask s) {
        return SubtaskResponse.builder()
                .id(s.getId())
                .taskId(s.getTask().getId())
                .title(s.getTitle())
                .completed(s.isCompleted())
                .position(s.getPosition())
                .createdAt(s.getCreatedAt())
                .updatedAt(s.getUpdatedAt())
                .build();
    }
}
