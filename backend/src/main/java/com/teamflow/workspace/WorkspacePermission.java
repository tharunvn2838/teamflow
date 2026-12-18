package com.teamflow.workspace;

/**
 * Fine-grained workspace permissions reusable across workspace, project, task, and analytics modules.
 */
public enum WorkspacePermission {
    WORKSPACE_READ(WorkspaceRole.VIEWER),
    WORKSPACE_UPDATE(WorkspaceRole.ADMIN),
    WORKSPACE_DELETE(WorkspaceRole.OWNER),
    WORKSPACE_TRANSFER_OWNERSHIP(WorkspaceRole.OWNER),
    MEMBER_READ(WorkspaceRole.VIEWER),
    MEMBER_INVITE(WorkspaceRole.ADMIN),
    MEMBER_MANAGE_ROLES(WorkspaceRole.ADMIN),
    MEMBER_REMOVE(WorkspaceRole.ADMIN),
    AUDIT_READ(WorkspaceRole.ADMIN),
    // Reserved for Phases 4-6 feature modules
    PROJECT_MANAGE(WorkspaceRole.ADMIN),
    TASK_WRITE(WorkspaceRole.MEMBER),
    COMMENT_WRITE(WorkspaceRole.MEMBER),
    COMMENT_MODERATE(WorkspaceRole.ADMIN);

    private final WorkspaceRole minimumRole;

    WorkspacePermission(WorkspaceRole minimumRole) {
        this.minimumRole = minimumRole;
    }

    public WorkspaceRole getMinimumRole() {
        return minimumRole;
    }

    public boolean isGrantedTo(WorkspaceRole role) {
        return role != null && role.hasAtLeast(minimumRole);
    }
}
