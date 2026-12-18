package com.teamflow.task;

import com.teamflow.common.exception.BusinessException;
import com.teamflow.common.exception.ResourceNotFoundException;
import com.teamflow.workspace.WorkspaceAuthorizationService;
import com.teamflow.workspace.WorkspaceMember;
import com.teamflow.workspace.WorkspacePermission;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Manages workspace-scoped task labels with uniqueness enforcement.
 */
@Service
@RequiredArgsConstructor
public class LabelService {

    private final LabelRepository labelRepository;
    private final WorkspaceAuthorizationService authorizationService;

    @Transactional(readOnly = true)
    public List<LabelResponse> listLabels(UUID workspaceId, UUID userId) {
        authorizationService.requirePermission(workspaceId, userId, WorkspacePermission.WORKSPACE_READ);
        return labelRepository.findAllByWorkspaceIdOrderByNameAsc(workspaceId).stream()
                .map(LabelService::toResponse)
                .toList();
    }

    @Transactional
    public LabelResponse createLabel(UUID workspaceId, UUID actorUserId, LabelRequest request) {
        WorkspaceMember actor = authorizationService.requirePermission(
                workspaceId, actorUserId, WorkspacePermission.TASK_WRITE);
        String name = request.getName().trim();
        if (labelRepository.existsByWorkspaceIdAndNameIgnoreCase(workspaceId, name)) {
            throw new BusinessException(
                    "Label '" + name + "' already exists in this workspace",
                    HttpStatus.CONFLICT,
                    "LABEL_ALREADY_EXISTS");
        }

        Label saved = labelRepository.save(Label.builder()
                .workspace(actor.getWorkspace())
                .name(name)
                .color(request.getColor().trim())
                .build());
        return toResponse(saved);
    }

    @Transactional
    public LabelResponse updateLabel(
            UUID workspaceId, UUID labelId, UUID actorUserId, LabelRequest request) {
        authorizationService.requirePermission(
                workspaceId, actorUserId, WorkspacePermission.TASK_WRITE);
        Label label = labelRepository.findByIdAndWorkspaceId(labelId, workspaceId)
                .orElseThrow(() -> new ResourceNotFoundException("Label not found"));

        String name = request.getName().trim();
        if (labelRepository.existsByWorkspaceIdAndNameIgnoreCaseAndIdNot(workspaceId, name, labelId)) {
            throw new BusinessException(
                    "Label '" + name + "' already exists in this workspace",
                    HttpStatus.CONFLICT,
                    "LABEL_ALREADY_EXISTS");
        }

        label.setName(name);
        label.setColor(request.getColor().trim());
        return toResponse(labelRepository.save(label));
    }

    @Transactional
    public void deleteLabel(UUID workspaceId, UUID labelId, UUID actorUserId) {
        authorizationService.requirePermission(
                workspaceId, actorUserId, WorkspacePermission.TASK_WRITE);
        Label label = labelRepository.findByIdAndWorkspaceId(labelId, workspaceId)
                .orElseThrow(() -> new ResourceNotFoundException("Label not found"));
        labelRepository.delete(label);
    }

    public static LabelResponse toResponse(Label label) {
        return LabelResponse.builder()
                .id(label.getId())
                .workspaceId(label.getWorkspace().getId())
                .name(label.getName())
                .color(label.getColor())
                .createdAt(label.getCreatedAt())
                .build();
    }
}
