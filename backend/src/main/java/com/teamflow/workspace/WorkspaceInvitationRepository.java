package com.teamflow.workspace;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WorkspaceInvitationRepository extends JpaRepository<WorkspaceInvitation, UUID> {

    @Modifying
    @Query("DELETE FROM WorkspaceInvitation i WHERE i.workspace.id = :workspaceId")
    void deleteAllByWorkspaceId(@Param("workspaceId") UUID workspaceId);

    @Query("SELECT i FROM WorkspaceInvitation i JOIN FETCH i.workspace JOIN FETCH i.invitedBy "
            + "WHERE i.tokenHash = :tokenHash")
    Optional<WorkspaceInvitation> findByTokenHashWithDetails(@Param("tokenHash") String tokenHash);

    @Query("SELECT i FROM WorkspaceInvitation i JOIN FETCH i.workspace JOIN FETCH i.invitedBy "
            + "WHERE i.id = :invitationId AND i.workspace.id = :workspaceId")
    Optional<WorkspaceInvitation> findByIdAndWorkspaceId(
            @Param("invitationId") UUID invitationId,
            @Param("workspaceId") UUID workspaceId);

    @Query("SELECT i FROM WorkspaceInvitation i JOIN FETCH i.workspace JOIN FETCH i.invitedBy "
            + "WHERE i.id = :invitationId")
    Optional<WorkspaceInvitation> findByIdWithDetails(@Param("invitationId") UUID invitationId);

    @Query("SELECT i FROM WorkspaceInvitation i JOIN FETCH i.invitedBy "
            + "WHERE i.workspace.id = :workspaceId AND i.status = :status "
            + "ORDER BY i.createdAt DESC")
    List<WorkspaceInvitation> findAllByWorkspaceIdAndStatusWithInviter(
            @Param("workspaceId") UUID workspaceId,
            @Param("status") InvitationStatus status);

    @Query("SELECT i FROM WorkspaceInvitation i JOIN FETCH i.workspace JOIN FETCH i.invitedBy "
            + "WHERE LOWER(i.email) = LOWER(:email) AND i.status = 'PENDING' AND i.expiresAt > :now "
            + "ORDER BY i.createdAt DESC")
    List<WorkspaceInvitation> findPendingForEmail(
            @Param("email") String email,
            @Param("now") Instant now);

    Optional<WorkspaceInvitation> findByWorkspaceIdAndEmailIgnoreCaseAndStatus(
            UUID workspaceId, String email, InvitationStatus status);
}
