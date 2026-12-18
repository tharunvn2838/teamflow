package com.teamflow.workspace;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface WorkspaceAuditLogRepository extends JpaRepository<WorkspaceAuditLog, UUID> {

    @Query("SELECT a FROM WorkspaceAuditLog a LEFT JOIN FETCH a.actor "
            + "WHERE a.workspace.id = :workspaceId ORDER BY a.createdAt DESC")
    List<WorkspaceAuditLog> findRecentByWorkspaceId(@Param("workspaceId") UUID workspaceId);

    @Modifying
    @Query("DELETE FROM WorkspaceAuditLog a WHERE a.workspace.id = :workspaceId")
    void deleteAllByWorkspaceId(@Param("workspaceId") UUID workspaceId);
}
