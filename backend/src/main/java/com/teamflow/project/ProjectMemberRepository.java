package com.teamflow.project;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProjectMemberRepository extends JpaRepository<ProjectMember, UUID> {

    @Query("SELECT pm FROM ProjectMember pm JOIN FETCH pm.user "
            + "WHERE pm.project.id = :projectId AND pm.workspace.id = :workspaceId "
            + "ORDER BY pm.assignedAt ASC")
    List<ProjectMember> findAllByProjectIdAndWorkspaceId(
            @Param("projectId") UUID projectId,
            @Param("workspaceId") UUID workspaceId);

    Optional<ProjectMember> findByProjectIdAndUserId(UUID projectId, UUID userId);

    boolean existsByProjectIdAndUserId(UUID projectId, UUID userId);

    @Modifying
    @Query("DELETE FROM ProjectMember pm WHERE pm.workspace.id = :workspaceId AND pm.user.id = :userId")
    int deleteAllForUserInWorkspace(@Param("workspaceId") UUID workspaceId, @Param("userId") UUID userId);
}
