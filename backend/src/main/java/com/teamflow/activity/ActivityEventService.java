package com.teamflow.activity;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.teamflow.common.dto.PageResponse;
import com.teamflow.common.exception.ResourceNotFoundException;
import com.teamflow.project.Project;
import com.teamflow.project.ProjectRepository;
import com.teamflow.task.Task;
import com.teamflow.task.TaskRepository;
import com.teamflow.user.User;
import com.teamflow.workspace.Workspace;
import com.teamflow.workspace.WorkspaceAuthorizationService;
import com.teamflow.workspace.WorkspacePermission;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

/**
 * Records structured workspace activity events within the active business transaction
 * and provides tenant-isolated feeds for workspaces, projects, and tasks.
 */
@Service
@RequiredArgsConstructor
public class ActivityEventService {

    private static final int DEFAULT_SIZE = 20;
    private static final int MAX_SIZE = 100;

    private final ActivityEventRepository activityEventRepository;
    private final WorkspaceAuthorizationService authorizationService;
    private final ProjectRepository projectRepository;
    private final TaskRepository taskRepository;
    private final ObjectMapper objectMapper;

    @Transactional
    public void record(
            Workspace workspace,
            UUID projectId,
            UUID taskId,
            User actor,
            String actionType,
            String resourceType,
            UUID resourceId,
            String description,
            Map<String, Object> safeMetadata) {
        if (workspace == null || resourceId == null) {
            return;
        }
        String serialized = null;
        if (safeMetadata != null && !safeMetadata.isEmpty()) {
            try {
                serialized = objectMapper.writeValueAsString(safeMetadata);
            } catch (JsonProcessingException ignored) {
                serialized = null;
            }
        }
        String safeDesc = description != null && description.length() > 500
                ? description.substring(0, 497) + "..."
                : (description != null ? description : actionType);

        ActivityEvent event = ActivityEvent.builder()
                .workspace(workspace)
                .projectId(projectId)
                .taskId(taskId)
                .actor(actor)
                .actionType(actionType)
                .resourceType(resourceType)
                .resourceId(resourceId)
                .description(safeDesc)
                .metadataJson(serialized)
                .build();
        activityEventRepository.save(event);
    }

    @Transactional(readOnly = true)
    public PageResponse<ActivityEventResponse> getWorkspaceActivity(
            UUID workspaceId, UUID actorUserId, String actionType, Integer page, Integer size) {
        authorizationService.requirePermission(workspaceId, actorUserId, WorkspacePermission.WORKSPACE_READ);
        Pageable pageable = toPageable(page, size);
        String filter = normalizeFilter(actionType);
        Page<ActivityEvent> result = activityEventRepository.findByWorkspaceId(workspaceId, filter, pageable);
        return PageResponse.from(result.map(this::toResponse));
    }

    @Transactional(readOnly = true)
    public PageResponse<ActivityEventResponse> getProjectActivity(
            UUID projectId, UUID actorUserId, String actionType, Integer page, Integer size) {
        Project project = projectRepository.findByIdWithWorkspace(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        authorizationService.requirePermission(
                project.getWorkspace().getId(), actorUserId, WorkspacePermission.WORKSPACE_READ);
        Pageable pageable = toPageable(page, size);
        String filter = normalizeFilter(actionType);
        Page<ActivityEvent> result = activityEventRepository.findByProjectId(projectId, filter, pageable);
        return PageResponse.from(result.map(this::toResponse));
    }

    @Transactional(readOnly = true)
    public PageResponse<ActivityEventResponse> getTaskActivity(
            UUID taskId, UUID actorUserId, String actionType, Integer page, Integer size) {
        Task task = taskRepository.findByIdWithDetails(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found"));
        authorizationService.requirePermission(
                task.getWorkspace().getId(), actorUserId, WorkspacePermission.WORKSPACE_READ);
        Pageable pageable = toPageable(page, size);
        String filter = normalizeFilter(actionType);
        Page<ActivityEvent> result = activityEventRepository.findByTaskId(taskId, filter, pageable);
        return PageResponse.from(result.map(this::toResponse));
    }

    private ActivityEventResponse toResponse(ActivityEvent event) {
        return ActivityEventResponse.builder()
                .id(event.getId())
                .workspaceId(event.getWorkspace().getId())
                .projectId(event.getProjectId())
                .taskId(event.getTaskId())
                .actorId(event.getActor() != null ? event.getActor().getId() : null)
                .actorName(event.getActor() != null ? event.getActor().getFullName() : "System")
                .actorAvatarUrl(event.getActor() != null ? event.getActor().getAvatarUrl() : null)
                .actionType(event.getActionType())
                .resourceType(event.getResourceType())
                .resourceId(event.getResourceId())
                .description(event.getDescription())
                .metadataJson(event.getMetadataJson())
                .createdAt(event.getCreatedAt())
                .build();
    }

    private Pageable toPageable(Integer page, Integer size) {
        int safePage = page != null && page >= 0 ? page : 0;
        int safeSize = size != null && size > 0 ? Math.min(size, MAX_SIZE) : DEFAULT_SIZE;
        return PageRequest.of(safePage, safeSize);
    }

    private String normalizeFilter(String actionType) {
        return (actionType == null || actionType.isBlank()) ? null : actionType.trim();
    }
}
