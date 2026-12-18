package com.teamflow.workspace;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface WorkspaceRepository extends JpaRepository<Workspace, UUID> {

    boolean existsBySlug(String slug);

    @Modifying
    @Query("DELETE FROM Workspace w WHERE w.id = :workspaceId")
    void deleteWorkspaceById(@Param("workspaceId") UUID workspaceId);
}
