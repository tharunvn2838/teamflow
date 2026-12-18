package com.teamflow.workspace;

import com.teamflow.common.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Centralized multi-tenant RBAC policy evaluator for workspace-scoped operations.
 */
@Service("workspaceAuth")
@RequiredArgsConstructor
public class WorkspaceAuthorizationService {

    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceMemberRepository workspaceMemberRepository;

    @Transactional(readOnly = true)
    public WorkspaceMember requireMembership(UUID workspaceId, UUID userId) {
        if (!workspaceRepository.existsById(workspaceId)) {
            throw new ResourceNotFoundException("Workspace not found");
        }
        return workspaceMemberRepository.findByWorkspaceIdAndUserId(workspaceId, userId)
                .orElseThrow(() -> new AccessDeniedException(
                        "You do not have access to this workspace"));
    }

    @Transactional(readOnly = true)
    public WorkspaceMember requirePermission(
            UUID workspaceId, UUID userId, WorkspacePermission permission) {
        WorkspaceMember membership = requireMembership(workspaceId, userId);
        if (!isPermissionGranted(membership, permission)) {
            throw new AccessDeniedException(
                    "Insufficient permissions for workspace action: " + permission.name());
        }
        return membership;
    }

    @Transactional(readOnly = true)
    public boolean hasPermission(UUID workspaceId, UUID userId, WorkspacePermission permission) {
        if (workspaceId == null || userId == null) {
            return false;
        }
        return workspaceMemberRepository.findByWorkspaceIdAndUserId(workspaceId, userId)
                .map(membership -> isPermissionGranted(membership, permission))
                .orElse(false);
    }

    private boolean isPermissionGranted(WorkspaceMember membership, WorkspacePermission permission) {
        WorkspaceRole role = membership.getRole();
        if (permission == WorkspacePermission.MEMBER_INVITE
                && role == WorkspaceRole.MEMBER
                && membership.getWorkspace().isAllowMemberInvites()) {
            return true;
        }
        return permission.isGrantedTo(role);
    }
}
