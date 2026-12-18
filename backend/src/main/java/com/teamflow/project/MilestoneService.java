package com.teamflow.project;

import com.teamflow.activity.ActivityEventService;
import com.teamflow.common.exception.BusinessException;
import com.teamflow.common.exception.ResourceNotFoundException;
import com.teamflow.workspace.WorkspaceAuthorizationService;
import com.teamflow.workspace.WorkspaceMember;
import com.teamflow.workspace.WorkspacePermission;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Manages project milestones with RBAC checks and structured activity tracking.
 */
@Service
@RequiredArgsConstructor
public class MilestoneService {

    private final ProjectMilestoneRepository milestoneRepository;
    private final ProjectRepository projectRepository;
    private final WorkspaceAuthorizationService authorizationService;
    private final ActivityEventService activityEventService;

    @Transactional(readOnly = true)
    public List<MilestoneResponse> listProjectMilestones(UUID projectId, UUID userId) {
        Project project = projectRepository.findByIdWithWorkspace(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        authorizationService.requirePermission(
                project.getWorkspace().getId(), userId, WorkspacePermission.WORKSPACE_READ);
        return milestoneRepository.findAllByProjectIdOrderByTargetDateAscCreatedAtAsc(projectId).stream()
                .map(MilestoneService::toResponse)
                .toList();
    }

    @Transactional
    public MilestoneResponse createMilestone(
            UUID projectId, UUID actorUserId, CreateMilestoneRequest request) {
        Project project = projectRepository.findByIdWithWorkspace(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        WorkspaceMember actor = authorizationService.requirePermission(
                project.getWorkspace().getId(), actorUserId, WorkspacePermission.PROJECT_MANAGE);

        ProjectMilestone saved = milestoneRepository.save(ProjectMilestone.builder()
                .workspace(project.getWorkspace())
                .project(project)
                .title(request.getTitle().trim())
                .description(request.getDescription() != null && !request.getDescription().isBlank()
                        ? request.getDescription().trim()
                        : null)
                .targetDate(request.getTargetDate())
                .completed(false)
                .createdBy(actor.getUser())
                .build());

        activityEventService.record(
                project.getWorkspace(), project.getId(), null, actor.getUser(),
                "MILESTONE_CREATED", "MILESTONE", saved.getId(),
                actor.getUser().getFullName() + " created milestone '" + saved.getTitle() + "' for " + project.getProjectKey(),
                Map.of("projectKey", project.getProjectKey(), "targetDate", saved.getTargetDate().toString()));

        return toResponse(saved);
    }

    @Transactional
    public MilestoneResponse updateMilestone(
            UUID milestoneId, UUID actorUserId, UpdateMilestoneRequest request) {
        ProjectMilestone milestone = milestoneRepository.findByIdWithDetails(milestoneId)
                .orElseThrow(() -> new ResourceNotFoundException("Milestone not found"));
        WorkspaceMember actor = authorizationService.requirePermission(
                milestone.getWorkspace().getId(), actorUserId, WorkspacePermission.PROJECT_MANAGE);

        if (request.getTitle() != null) {
            if (request.getTitle().isBlank()) {
                throw new BusinessException("Milestone title cannot be blank", HttpStatus.BAD_REQUEST, "INVALID_TITLE");
            }
            milestone.setTitle(request.getTitle().trim());
        }
        if (request.getDescription() != null) {
            milestone.setDescription(request.getDescription().isBlank() ? null : request.getDescription().trim());
        }
        if (request.getTargetDate() != null) {
            milestone.setTargetDate(request.getTargetDate());
        }
        Boolean prevCompleted = milestone.isCompleted();
        if (request.getCompleted() != null) {
            milestone.setCompleted(request.getCompleted());
            milestone.setCompletedAt(request.getCompleted()
                    ? (milestone.getCompletedAt() != null ? milestone.getCompletedAt() : Instant.now())
                    : null);
        }

        ProjectMilestone saved = milestoneRepository.save(milestone);
        if (request.getCompleted() != null && !prevCompleted.equals(saved.isCompleted())) {
            activityEventService.record(
                    saved.getWorkspace(), saved.getProject().getId(), null, actor.getUser(),
                    saved.isCompleted() ? "MILESTONE_COMPLETED" : "MILESTONE_REOPENED",
                    "MILESTONE", saved.getId(),
                    actor.getUser().getFullName()
                            + (saved.isCompleted() ? " completed milestone '" : " reopened milestone '")
                            + saved.getTitle() + "'",
                    Map.of("projectKey", saved.getProject().getProjectKey()));
        }

        return toResponse(saved);
    }

    @Transactional
    public void deleteMilestone(UUID milestoneId, UUID actorUserId) {
        ProjectMilestone milestone = milestoneRepository.findByIdWithDetails(milestoneId)
                .orElseThrow(() -> new ResourceNotFoundException("Milestone not found"));
        WorkspaceMember actor = authorizationService.requirePermission(
                milestone.getWorkspace().getId(), actorUserId, WorkspacePermission.PROJECT_MANAGE);

        milestoneRepository.delete(milestone);
        activityEventService.record(
                milestone.getWorkspace(), milestone.getProject().getId(), null, actor.getUser(),
                "MILESTONE_DELETED", "PROJECT", milestone.getProject().getId(),
                actor.getUser().getFullName() + " deleted milestone '" + milestone.getTitle() + "'",
                Map.of("projectKey", milestone.getProject().getProjectKey()));
    }

    public static MilestoneResponse toResponse(ProjectMilestone m) {
        return MilestoneResponse.builder()
                .id(m.getId())
                .workspaceId(m.getWorkspace().getId())
                .projectId(m.getProject().getId())
                .projectKey(m.getProject().getProjectKey())
                .projectName(m.getProject().getName())
                .title(m.getTitle())
                .description(m.getDescription())
                .targetDate(m.getTargetDate())
                .completed(m.isCompleted())
                .completedAt(m.getCompletedAt())
                .createdById(m.getCreatedBy() != null ? m.getCreatedBy().getId() : null)
                .createdByName(m.getCreatedBy() != null ? m.getCreatedBy().getFullName() : "System")
                .version(m.getVersion())
                .createdAt(m.getCreatedAt())
                .updatedAt(m.getUpdatedAt())
                .build();
    }
}
