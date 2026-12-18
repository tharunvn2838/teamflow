package com.teamflow.workspace;

/**
 * Workspace-scoped RBAC roles ordered by privilege hierarchy.
 */
public enum WorkspaceRole {
    VIEWER(1),
    MEMBER(2),
    ADMIN(3),
    OWNER(4);

    private final int level;

    WorkspaceRole(int level) {
        this.level = level;
    }

    public boolean hasAtLeast(WorkspaceRole required) {
        return this.level >= required.level;
    }

    public int getLevel() {
        return level;
    }
}
