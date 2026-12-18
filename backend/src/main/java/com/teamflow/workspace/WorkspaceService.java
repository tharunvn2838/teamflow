package com.teamflow.workspace;

import com.teamflow.common.exception.BusinessException;
import com.teamflow.common.exception.ResourceNotFoundException;
import com.teamflow.common.util.SlugUtils;
import com.teamflow.notification.CollaborationNotifier;
import com.teamflow.project.ProjectMemberRepository;
import com.teamflow.project.ProjectRepository;
import com.teamflow.task.TaskRepository;
import com.teamflow.user.User;
import com.teamflow.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Multi-tenant workspace lifecycle, settings, membership, and ownership management.
 */
@Service
@RequiredArgsConstructor
public class WorkspaceService {

    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceMemberRepository memberRepository;
    private final WorkspaceInvitationRepository invitationRepository;
    private final WorkspaceAuditLogRepository auditLogRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final TaskRepository taskRepository;
    private final UserRepository userRepository;
    private final WorkspaceAuthorizationService authorizationService;
    private final WorkspaceAuditService auditService;

    @Autowired(required = false)
    private CollaborationNotifier collaborationNotifier;

    @Transactional
    public WorkspaceResponse createWorkspace(UUID userId, CreateWorkspaceRequest request) {
        User owner = userRepository.findById(userId)
                .filter(User::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found"));

        String name = request.getName().trim();
        String slug = generateUniqueSlug(name);

        Workspace workspace = Workspace.builder()
                .name(name)
                .slug(slug)
                .description(trimToNull(request.getDescription()))
                .owner(owner)
                .defaultMemberRole(WorkspaceRole.MEMBER)
                .allowMemberInvites(false)
                .build();
        Workspace savedWorkspace = workspaceRepository.save(workspace);

        WorkspaceMember ownerMember = WorkspaceMember.builder()
                .workspace(savedWorkspace)
                .user(owner)
                .role(WorkspaceRole.OWNER)
                .build();
        memberRepository.save(ownerMember);

        auditService.record(
                savedWorkspace,
                owner,
                "WORKSPACE_CREATED",
                "WORKSPACE",
                savedWorkspace.getId(),
                "Created workspace '" + savedWorkspace.getName() + "'");
        if (collaborationNotifier != null) {
            collaborationNotifier.onWorkspaceCreated(savedWorkspace, owner);
        }

        return toResponse(savedWorkspace, WorkspaceRole.OWNER, 1L);
    }

    @Transactional(readOnly = true)
    public List<WorkspaceResponse> listUserWorkspaces(UUID userId) {
        return memberRepository.findAllByUserIdWithWorkspace(userId).stream()
                .map(membership -> {
                    Workspace ws = membership.getWorkspace();
                    long memberCount = memberRepository.countByWorkspaceId(ws.getId());
                    return toResponse(ws, membership.getRole(), memberCount);
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public WorkspaceResponse getWorkspace(UUID workspaceId, UUID userId) {
        WorkspaceMember membership = authorizationService.requirePermission(
                workspaceId, userId, WorkspacePermission.WORKSPACE_READ);
        long memberCount = memberRepository.countByWorkspaceId(workspaceId);
        return toResponse(membership.getWorkspace(), membership.getRole(), memberCount);
    }

    @Transactional
    public WorkspaceResponse updateWorkspace(
            UUID workspaceId, UUID userId, UpdateWorkspaceRequest request) {
        WorkspaceMember actor = authorizationService.requirePermission(
                workspaceId, userId, WorkspacePermission.WORKSPACE_UPDATE);

        if (request.getDefaultMemberRole() != WorkspaceRole.MEMBER
                && request.getDefaultMemberRole() != WorkspaceRole.VIEWER) {
            throw new BusinessException(
                    "Default member role must be MEMBER or VIEWER",
                    HttpStatus.BAD_REQUEST,
                    "INVALID_DEFAULT_ROLE");
        }

        Workspace workspace = actor.getWorkspace();
        workspace.setName(request.getName().trim());
        workspace.setDescription(trimToNull(request.getDescription()));
        workspace.setDefaultMemberRole(request.getDefaultMemberRole());
        workspace.setAllowMemberInvites(request.isAllowMemberInvites());

        Workspace saved = workspaceRepository.save(workspace);

        auditService.record(
                saved,
                actor.getUser(),
                "WORKSPACE_UPDATED",
                "WORKSPACE",
                saved.getId(),
                "Updated settings for workspace '" + saved.getName() + "'");
        if (collaborationNotifier != null) {
            collaborationNotifier.onWorkspaceUpdated(saved, actor.getUser());
        }

        long memberCount = memberRepository.countByWorkspaceId(workspaceId);
        return toResponse(saved, actor.getRole(), memberCount);
    }

    @Transactional
    public void deleteWorkspace(UUID workspaceId, UUID userId) {
        authorizationService.requirePermission(
                workspaceId, userId, WorkspacePermission.WORKSPACE_DELETE);
        auditLogRepository.deleteAllByWorkspaceId(workspaceId);
        invitationRepository.deleteAllByWorkspaceId(workspaceId);
        memberRepository.deleteAllByWorkspaceId(workspaceId);
        workspaceRepository.deleteWorkspaceById(workspaceId);
    }

    @Transactional
    public void leaveWorkspace(UUID workspaceId, UUID userId) {
        WorkspaceMember membership = authorizationService.requireMembership(workspaceId, userId);

        if (membership.getRole() == WorkspaceRole.OWNER) {
            long ownerCount = memberRepository.countByWorkspaceIdAndRole(workspaceId, WorkspaceRole.OWNER);
            if (ownerCount <= 1) {
                throw new BusinessException(
                        "You are the sole owner of this workspace. Transfer ownership or delete the workspace instead.",
                        HttpStatus.CONFLICT,
                        "FINAL_OWNER_PROTECTED");
            }
        }

        Workspace workspace = membership.getWorkspace();
        User leavingUser = membership.getUser();
        clearWorkspaceAssignments(workspaceId, leavingUser.getId());
        memberRepository.delete(membership);

        auditService.record(
                workspace,
                leavingUser,
                "MEMBER_LEFT",
                "USER",
                leavingUser.getId(),
                leavingUser.getEmail() + " left the workspace");
        if (collaborationNotifier != null) {
            collaborationNotifier.onMemberRemovedOrLeft(
                    workspace, leavingUser, leavingUser.getId(),
                    leavingUser.getFullName() + " left the workspace", true);
        }
    }

    @Transactional(readOnly = true)
    public List<WorkspaceMemberResponse> listMembers(UUID workspaceId, UUID userId) {
        authorizationService.requirePermission(workspaceId, userId, WorkspacePermission.MEMBER_READ);
        return memberRepository.findAllByWorkspaceIdWithUser(workspaceId).stream()
                .map(this::toMemberResponse)
                .toList();
    }

    @Transactional
    public WorkspaceMemberResponse updateMemberRole(
            UUID workspaceId, UUID actorUserId, UUID memberId, UpdateMemberRoleRequest request) {
        WorkspaceMember actor = authorizationService.requirePermission(
                workspaceId, actorUserId, WorkspacePermission.MEMBER_MANAGE_ROLES);

        WorkspaceMember target = memberRepository.findByIdAndWorkspaceId(memberId, workspaceId)
                .orElseThrow(() -> new ResourceNotFoundException("Workspace member not found"));

        if (target.getUser().getId().equals(actorUserId)) {
            throw new BusinessException(
                    "Members cannot modify their own role",
                    HttpStatus.BAD_REQUEST,
                    "CANNOT_MODIFY_OWN_ROLE");
        }

        WorkspaceRole newRole = request.getRole();
        if (newRole == WorkspaceRole.OWNER) {
            throw new BusinessException(
                    "Use ownership transfer to assign the OWNER role",
                    HttpStatus.BAD_REQUEST,
                    "USE_OWNERSHIP_TRANSFER");
        }

        if (actor.getRole() == WorkspaceRole.ADMIN) {
            if (target.getRole().hasAtLeast(WorkspaceRole.ADMIN)) {
                throw new AccessDeniedException(
                        "Admins cannot modify the role of an OWNER or another ADMIN");
            }
            if (newRole.hasAtLeast(WorkspaceRole.ADMIN)) {
                throw new AccessDeniedException(
                        "Admins cannot promote members to ADMIN or OWNER");
            }
        }

        if (target.getRole() == WorkspaceRole.OWNER) {
            long ownerCount = memberRepository.countByWorkspaceIdAndRole(workspaceId, WorkspaceRole.OWNER);
            if (ownerCount <= 1) {
                throw new BusinessException(
                        "Cannot demote the final workspace owner",
                        HttpStatus.CONFLICT,
                        "FINAL_OWNER_PROTECTED");
            }
        }

        WorkspaceRole previousRole = target.getRole();
        target.setRole(newRole);
        WorkspaceMember saved = memberRepository.save(target);

        auditService.record(
                actor.getWorkspace(),
                actor.getUser(),
                "MEMBER_ROLE_CHANGED",
                "MEMBER",
                saved.getId(),
                "Changed " + saved.getUser().getEmail() + " role from " + previousRole + " to " + newRole);
        if (collaborationNotifier != null) {
            collaborationNotifier.onMemberRoleChanged(
                    actor.getWorkspace(), actor.getUser(), saved.getUser(), previousRole, newRole);
        }

        return toMemberResponse(saved);
    }

    @Transactional
    public void removeMember(UUID workspaceId, UUID actorUserId, UUID memberId) {
        WorkspaceMember actor = authorizationService.requirePermission(
                workspaceId, actorUserId, WorkspacePermission.MEMBER_REMOVE);

        WorkspaceMember target = memberRepository.findByIdAndWorkspaceId(memberId, workspaceId)
                .orElseThrow(() -> new ResourceNotFoundException("Workspace member not found"));

        if (target.getUser().getId().equals(actorUserId)) {
            throw new BusinessException(
                    "Use leave workspace instead of removing yourself",
                    HttpStatus.BAD_REQUEST,
                    "CANNOT_REMOVE_SELF");
        }

        if (actor.getRole() == WorkspaceRole.ADMIN && target.getRole().hasAtLeast(WorkspaceRole.ADMIN)) {
            throw new AccessDeniedException(
                    "Admins cannot remove an OWNER or another ADMIN");
        }

        if (target.getRole() == WorkspaceRole.OWNER) {
            long ownerCount = memberRepository.countByWorkspaceIdAndRole(workspaceId, WorkspaceRole.OWNER);
            if (ownerCount <= 1) {
                throw new BusinessException(
                        "Cannot remove the final workspace owner",
                        HttpStatus.CONFLICT,
                        "FINAL_OWNER_PROTECTED");
            }
        }

        String removedEmail = target.getUser().getEmail();
        UUID targetUserId = target.getUser().getId();
        clearWorkspaceAssignments(workspaceId, targetUserId);
        memberRepository.delete(target);

        auditService.record(
                actor.getWorkspace(),
                actor.getUser(),
                "MEMBER_REMOVED",
                "USER",
                targetUserId,
                "Removed member " + removedEmail);
        if (collaborationNotifier != null) {
            collaborationNotifier.onMemberRemovedOrLeft(
                    actor.getWorkspace(), actor.getUser(), targetUserId,
                    actor.getUser().getFullName() + " removed a workspace member", false);
        }
    }

    @Transactional
    public WorkspaceResponse transferOwnership(
            UUID workspaceId, UUID actorUserId, TransferOwnershipRequest request) {
        WorkspaceMember currentOwner = authorizationService.requirePermission(
                workspaceId, actorUserId, WorkspacePermission.WORKSPACE_TRANSFER_OWNERSHIP);

        WorkspaceMember targetOwner = memberRepository
                .findByIdAndWorkspaceId(request.getTargetMemberId(), workspaceId)
                .orElseThrow(() -> new ResourceNotFoundException("Target workspace member not found"));

        if (targetOwner.getUser().getId().equals(actorUserId)) {
            throw new BusinessException(
                    "You are already the owner of this workspace",
                    HttpStatus.BAD_REQUEST,
                    "ALREADY_OWNER");
        }

        Workspace workspace = currentOwner.getWorkspace();
        targetOwner.setRole(WorkspaceRole.OWNER);
        currentOwner.setRole(WorkspaceRole.ADMIN);
        workspace.setOwner(targetOwner.getUser());

        memberRepository.save(targetOwner);
        memberRepository.save(currentOwner);
        Workspace savedWorkspace = workspaceRepository.save(workspace);

        auditService.record(
                savedWorkspace,
                currentOwner.getUser(),
                "OWNERSHIP_TRANSFERRED",
                "USER",
                targetOwner.getUser().getId(),
                "Transferred ownership from " + currentOwner.getUser().getEmail()
                        + " to " + targetOwner.getUser().getEmail());
        if (collaborationNotifier != null) {
            collaborationNotifier.onOwnershipTransferred(
                    savedWorkspace, currentOwner.getUser(), targetOwner.getUser());
        }

        long memberCount = memberRepository.countByWorkspaceId(workspaceId);
        return toResponse(savedWorkspace, WorkspaceRole.ADMIN, memberCount);
    }

    private void clearWorkspaceAssignments(UUID workspaceId, UUID userId) {
        taskRepository.unassignAllForUserInWorkspace(workspaceId, userId);
        projectRepository.clearLeadForUserInWorkspace(workspaceId, userId);
        projectMemberRepository.deleteAllForUserInWorkspace(workspaceId, userId);
    }

    private String generateUniqueSlug(String name) {
        String baseSlug = SlugUtils.toSlug(name);
        if (!workspaceRepository.existsBySlug(baseSlug)) {
            return baseSlug;
        }
        for (int i = 0; i < 10; i++) {
            String candidate = baseSlug + "-" + UUID.randomUUID().toString().substring(0, 6);
            if (!workspaceRepository.existsBySlug(candidate)) {
                return candidate;
            }
        }
        return baseSlug + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private WorkspaceResponse toResponse(Workspace ws, WorkspaceRole currentUserRole, long memberCount) {
        return WorkspaceResponse.builder()
                .id(ws.getId())
                .name(ws.getName())
                .slug(ws.getSlug())
                .description(ws.getDescription())
                .ownerId(ws.getOwner().getId())
                .ownerName(ws.getOwner().getFullName())
                .currentUserRole(currentUserRole)
                .defaultMemberRole(ws.getDefaultMemberRole())
                .allowMemberInvites(ws.isAllowMemberInvites())
                .memberCount(memberCount)
                .version(ws.getVersion())
                .createdAt(ws.getCreatedAt())
                .updatedAt(ws.getUpdatedAt())
                .build();
    }

    private WorkspaceMemberResponse toMemberResponse(WorkspaceMember member) {
        User u = member.getUser();
        return WorkspaceMemberResponse.builder()
                .id(member.getId())
                .userId(u.getId())
                .email(u.getEmail())
                .fullName(u.getFullName())
                .avatarUrl(u.getAvatarUrl())
                .role(member.getRole())
                .joinedAt(member.getJoinedAt())
                .build();
    }
}
