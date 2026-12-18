package com.teamflow.workspace;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WorkspaceMemberRepository extends JpaRepository<WorkspaceMember, UUID> {

    @Modifying
    @Query("DELETE FROM WorkspaceMember m WHERE m.workspace.id = :workspaceId")
    void deleteAllByWorkspaceId(@Param("workspaceId") UUID workspaceId);

    @Query("SELECT m FROM WorkspaceMember m JOIN FETCH m.workspace JOIN FETCH m.user "
            + "WHERE m.workspace.id = :workspaceId AND m.user.id = :userId")
    Optional<WorkspaceMember> findByWorkspaceIdAndUserId(
            @Param("workspaceId") UUID workspaceId,
            @Param("userId") UUID userId);

    @Query("SELECT m FROM WorkspaceMember m JOIN FETCH m.workspace w JOIN FETCH w.owner "
            + "WHERE m.user.id = :userId ORDER BY m.joinedAt ASC")
    List<WorkspaceMember> findAllByUserIdWithWorkspace(@Param("userId") UUID userId);

    @Query("SELECT m FROM WorkspaceMember m JOIN FETCH m.user "
            + "WHERE m.workspace.id = :workspaceId ORDER BY m.joinedAt ASC")
    List<WorkspaceMember> findAllByWorkspaceIdWithUser(@Param("workspaceId") UUID workspaceId);

    @Query("SELECT m FROM WorkspaceMember m JOIN FETCH m.user JOIN FETCH m.workspace "
            + "WHERE m.id = :memberId AND m.workspace.id = :workspaceId")
    Optional<WorkspaceMember> findByIdAndWorkspaceId(
            @Param("memberId") UUID memberId,
            @Param("workspaceId") UUID workspaceId);

    long countByWorkspaceId(UUID workspaceId);

    long countByWorkspaceIdAndRole(UUID workspaceId, WorkspaceRole role);

    boolean existsByWorkspaceIdAndUserId(UUID workspaceId, UUID userId);

    boolean existsByWorkspaceIdAndUserEmailIgnoreCase(UUID workspaceId, String email);
}
