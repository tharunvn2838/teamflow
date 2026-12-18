package com.teamflow.project;

import com.teamflow.common.exception.BusinessException;
import com.teamflow.common.exception.ResourceNotFoundException;
import com.teamflow.notification.CollaborationNotifier;
import com.teamflow.task.TaskRepository;
import com.teamflow.task.TaskStatus;
import com.teamflow.user.User;
import com.teamflow.user.UserRepository;
import com.teamflow.workspace.Workspace;
import com.teamflow.workspace.WorkspaceAuditService;
import com.teamflow.workspace.WorkspaceAuthorizationService;
import com.teamflow.workspace.WorkspaceMember;
import com.teamflow.workspace.WorkspaceMemberRepository;
import com.teamflow.workspace.WorkspacePermission;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Business logic for workspace-scoped project lifecycle, archiving, and project membership.
 */
@Service
@RequiredArgsConstructor
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final TaskRepository taskRepository;
    private final WorkspaceMemberRepository workspaceMemberRepository;
    private final UserRepository userRepository;
    private final WorkspaceAuthorizationService authorizationService;
    private final WorkspaceAuditService auditService;

    @Autowired(required = false)
    private CollaborationNotifier collaborationNotifier;

    @Transactional
    public ProjectResponse createProject(
            UUID workspaceId, UUID actorUserId, CreateProjectRequest request) {
        WorkspaceMember actor = authorizationService.requirePermission(
                workspaceId, actorUserId, WorkspacePermission.PROJECT_MANAGE);

        String normalizedKey = request.getProjectKey().trim().toUpperCase(Locale.ROOT);
        if (projectRepository.existsByWorkspaceIdAndProjectKeyIgnoreCase(workspaceId, normalizedKey)) {
            throw new BusinessException(
                    "Project key '" + normalizedKey + "' already exists in this workspace",
                    HttpStatus.CONFLICT,
                    "PROJECT_KEY_EXISTS");
        }

        validateDates(request.getStartDate(), request.getDueDate());
        User lead = resolveProjectLead(workspaceId, request.getLeadId(), actor.getUser());
        ProjectStatus status = request.getStatus() != null ? request.getStatus() : ProjectStatus.ACTIVE;

        Workspace workspace = actor.getWorkspace();
        Project project = Project.builder()
                .workspace(workspace)
                .projectKey(normalizedKey)
                .name(request.getName().trim())
                .description(trimToNull(request.getDescription()))
                .status(status)
                .priority(request.getPriority())
                .lead(lead)
                .startDate(request.getStartDate())
                .dueDate(request.getDueDate())
                .archivedAt(status == ProjectStatus.ARCHIVED ? Instant.now() : null)
                .createdBy(actor.getUser())
                .build();

        Project saved = projectRepository.save(project);

        if (lead != null) {
            projectMemberRepository.save(ProjectMember.builder()
                    .workspace(workspace)
                    .project(saved)
                    .user(lead)
                    .build());
        }

        auditService.record(
                workspace,
                actor.getUser(),
                "PROJECT_CREATED",
                "PROJECT",
                saved.getId(),
                "Created project " + saved.getProjectKey() + " (" + saved.getName() + ")");
        if (collaborationNotifier != null) {
            collaborationNotifier.onProjectCreated(saved, actor.getUser());
        }

        return toResponse(saved, 0L, 0L);
    }

    @Transactional(readOnly = true)
    public List<ProjectResponse> listProjects(
            UUID workspaceId, UUID userId, boolean includeArchived) {
        authorizationService.requirePermission(workspaceId, userId, WorkspacePermission.WORKSPACE_READ);

        List<Project> projects = projectRepository.findAllByWorkspaceIdWithLead(workspaceId).stream()
                .filter(p -> includeArchived || p.getStatus() != ProjectStatus.ARCHIVED)
                .toList();

        if (projects.isEmpty()) {
            return List.of();
        }

        List<UUID> projectIds = projects.stream().map(Project::getId).toList();
        Map<UUID, long[]> counts = loadTaskCounts(projectIds);

        return projects.stream()
                .map(p -> {
                    long[] c = counts.getOrDefault(p.getId(), new long[]{0L, 0L});
                    return toResponse(p, c[0], c[1]);
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public ProjectResponse getProject(UUID workspaceId, UUID projectId, UUID userId) {
        authorizationService.requirePermission(workspaceId, userId, WorkspacePermission.WORKSPACE_READ);
        Project project = findProjectInWorkspace(workspaceId, projectId);
        long[] c = loadTaskCounts(List.of(projectId)).getOrDefault(projectId, new long[]{0L, 0L});
        return toResponse(project, c[0], c[1]);
    }

    @Transactional
    public ProjectResponse updateProject(
            UUID workspaceId, UUID projectId, UUID actorUserId, UpdateProjectRequest request) {
        WorkspaceMember actor = authorizationService.requirePermission(
                workspaceId, actorUserId, WorkspacePermission.PROJECT_MANAGE);

        Project project = findProjectInWorkspace(workspaceId, projectId);
        validateDates(request.getStartDate(), request.getDueDate());
        User lead = request.getLeadId() != null
                ? resolveProjectLead(workspaceId, request.getLeadId(), null)
                : null;

        project.setName(request.getName().trim());
        project.setDescription(trimToNull(request.getDescription()));
        project.setPriority(request.getPriority());
        project.setLead(lead);
        project.setStartDate(request.getStartDate());
        project.setDueDate(request.getDueDate());

        if (request.getStatus() == ProjectStatus.ARCHIVED && project.getArchivedAt() == null) {
            project.setArchivedAt(Instant.now());
        } else if (request.getStatus() != ProjectStatus.ARCHIVED) {
            project.setArchivedAt(null);
        }
        project.setStatus(request.getStatus());

        Project saved = projectRepository.save(project);

        auditService.record(
                actor.getWorkspace(),
                actor.getUser(),
                "PROJECT_UPDATED",
                "PROJECT",
                saved.getId(),
                "Updated project " + saved.getProjectKey());
        if (collaborationNotifier != null) {
            collaborationNotifier.onProjectUpdated(saved, actor.getUser());
        }

        long[] c = loadTaskCounts(List.of(projectId)).getOrDefault(projectId, new long[]{0L, 0L});
        return toResponse(saved, c[0], c[1]);
    }

    @Transactional
    public ProjectResponse archiveProject(UUID workspaceId, UUID projectId, UUID actorUserId) {
        WorkspaceMember actor = authorizationService.requirePermission(
                workspaceId, actorUserId, WorkspacePermission.PROJECT_MANAGE);
        Project project = findProjectInWorkspace(workspaceId, projectId);
        project.setStatus(ProjectStatus.ARCHIVED);
        if (project.getArchivedAt() == null) {
            project.setArchivedAt(Instant.now());
        }
        Project saved = projectRepository.save(project);
        auditService.record(
                actor.getWorkspace(),
                actor.getUser(),
                "PROJECT_ARCHIVED",
                "PROJECT",
                saved.getId(),
                "Archived project " + saved.getProjectKey());
        if (collaborationNotifier != null) {
            collaborationNotifier.onProjectArchived(saved, actor.getUser(), true);
        }
        long[] c = loadTaskCounts(List.of(projectId)).getOrDefault(projectId, new long[]{0L, 0L});
        return toResponse(saved, c[0], c[1]);
    }

    @Transactional
    public ProjectResponse restoreProject(UUID workspaceId, UUID projectId, UUID actorUserId) {
        WorkspaceMember actor = authorizationService.requirePermission(
                workspaceId, actorUserId, WorkspacePermission.PROJECT_MANAGE);
        Project project = findProjectInWorkspace(workspaceId, projectId);
        project.setStatus(ProjectStatus.ACTIVE);
        project.setArchivedAt(null);
        Project saved = projectRepository.save(project);
        auditService.record(
                actor.getWorkspace(),
                actor.getUser(),
                "PROJECT_RESTORED",
                "PROJECT",
                saved.getId(),
                "Restored project " + saved.getProjectKey());
        if (collaborationNotifier != null) {
            collaborationNotifier.onProjectArchived(saved, actor.getUser(), false);
        }
        long[] c = loadTaskCounts(List.of(projectId)).getOrDefault(projectId, new long[]{0L, 0L});
        return toResponse(saved, c[0], c[1]);
    }

    @Transactional
    public void deleteProject(UUID workspaceId, UUID projectId, UUID actorUserId) {
        WorkspaceMember actor = authorizationService.requirePermission(
                workspaceId, actorUserId, WorkspacePermission.PROJECT_MANAGE);
        Project project = findProjectInWorkspace(workspaceId, projectId);
        String key = project.getProjectKey();
        projectRepository.delete(project);
        auditService.record(
                actor.getWorkspace(),
                actor.getUser(),
                "PROJECT_DELETED",
                "PROJECT",
                projectId,
                "Deleted project " + key);
    }

    @Transactional(readOnly = true)
    public List<ProjectMemberResponse> listProjectMembers(
            UUID workspaceId, UUID projectId, UUID userId) {
        authorizationService.requirePermission(workspaceId, userId, WorkspacePermission.WORKSPACE_READ);
        findProjectInWorkspace(workspaceId, projectId);
        return projectMemberRepository.findAllByProjectIdAndWorkspaceId(projectId, workspaceId).stream()
                .map(pm -> ProjectMemberResponse.builder()
                        .id(pm.getId())
                        .userId(pm.getUser().getId())
                        .fullName(pm.getUser().getFullName())
                        .email(pm.getUser().getEmail())
                        .avatarUrl(pm.getUser().getAvatarUrl())
                        .assignedAt(pm.getAssignedAt())
                        .build())
                .toList();
    }

    @Transactional
    public ProjectMemberResponse addProjectMember(
            UUID workspaceId, UUID projectId, UUID actorUserId, AddProjectMemberRequest request) {
        WorkspaceMember actor = authorizationService.requirePermission(
                workspaceId, actorUserId, WorkspacePermission.PROJECT_MANAGE);
        Project project = findProjectInWorkspace(workspaceId, projectId);

        if (!workspaceMemberRepository.existsByWorkspaceIdAndUserId(workspaceId, request.getUserId())) {
            throw new BusinessException(
                    "Only members of this workspace can be assigned to the project",
                    HttpStatus.BAD_REQUEST,
                    "USER_NOT_WORKSPACE_MEMBER");
        }

        if (projectMemberRepository.existsByProjectIdAndUserId(projectId, request.getUserId())) {
            throw new BusinessException(
                    "User is already assigned to this project",
                    HttpStatus.CONFLICT,
                    "ALREADY_PROJECT_MEMBER");
        }

        User memberUser = userRepository.findById(request.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        ProjectMember saved = projectMemberRepository.save(ProjectMember.builder()
                .workspace(actor.getWorkspace())
                .project(project)
                .user(memberUser)
                .build());

        return ProjectMemberResponse.builder()
                .id(saved.getId())
                .userId(memberUser.getId())
                .fullName(memberUser.getFullName())
                .email(memberUser.getEmail())
                .avatarUrl(memberUser.getAvatarUrl())
                .assignedAt(saved.getAssignedAt())
                .build();
    }

    @Transactional
    public void removeProjectMember(
            UUID workspaceId, UUID projectId, UUID actorUserId, UUID memberUserId) {
        authorizationService.requirePermission(
                workspaceId, actorUserId, WorkspacePermission.PROJECT_MANAGE);
        findProjectInWorkspace(workspaceId, projectId);
        ProjectMember pm = projectMemberRepository.findByProjectIdAndUserId(projectId, memberUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Project member not found"));
        projectMemberRepository.delete(pm);
    }

    private Project findProjectInWorkspace(UUID workspaceId, UUID projectId) {
        return projectRepository.findByIdAndWorkspaceIdWithDetails(projectId, workspaceId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));
    }

    private User resolveProjectLead(UUID workspaceId, UUID leadId, User fallbackLead) {
        if (leadId == null) {
            return fallbackLead;
        }
        WorkspaceMember member = workspaceMemberRepository.findByWorkspaceIdAndUserId(workspaceId, leadId)
                .orElseThrow(() -> new BusinessException(
                        "Project lead must be an active member of this workspace",
                        HttpStatus.BAD_REQUEST,
                        "INVALID_PROJECT_LEAD"));
        return member.getUser();
    }

    private void validateDates(LocalDate startDate, LocalDate dueDate) {
        if (startDate != null && dueDate != null && dueDate.isBefore(startDate)) {
            throw new BusinessException(
                    "Target completion date cannot be earlier than start date",
                    HttpStatus.BAD_REQUEST,
                    "INVALID_DATE_RANGE");
        }
    }

    private Map<UUID, long[]> loadTaskCounts(List<UUID> projectIds) {
        Map<UUID, long[]> map = new HashMap<>();
        for (Object[] row : taskRepository.countStatusByProjectIds(projectIds)) {
            UUID pid = (UUID) row[0];
            TaskStatus status = (TaskStatus) row[1];
            long count = ((Number) row[2]).longValue();
            long[] entry = map.computeIfAbsent(pid, k -> new long[]{0L, 0L});
            entry[0] += count;
            if (status == TaskStatus.DONE) {
                entry[1] += count;
            }
        }
        return map;
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private ProjectResponse toResponse(Project p, long totalTasks, long completedTasks) {
        return ProjectResponse.builder()
                .id(p.getId())
                .workspaceId(p.getWorkspace().getId())
                .projectKey(p.getProjectKey())
                .name(p.getName())
                .description(p.getDescription())
                .status(p.getStatus())
                .priority(p.getPriority())
                .leadId(p.getLead() != null ? p.getLead().getId() : null)
                .leadName(p.getLead() != null ? p.getLead().getFullName() : null)
                .startDate(p.getStartDate())
                .dueDate(p.getDueDate())
                .archivedAt(p.getArchivedAt())
                .createdById(p.getCreatedBy().getId())
                .createdByName(p.getCreatedBy().getFullName())
                .totalTasks(totalTasks)
                .completedTasks(completedTasks)
                .version(p.getVersion())
                .createdAt(p.getCreatedAt())
                .updatedAt(p.getUpdatedAt())
                .build();
    }
}
