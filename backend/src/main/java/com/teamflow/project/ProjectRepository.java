package com.teamflow.project;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProjectRepository extends JpaRepository<Project, UUID> {

    @Query("SELECT p FROM Project p LEFT JOIN FETCH p.lead JOIN FETCH p.createdBy "
            + "WHERE p.workspace.id = :workspaceId ORDER BY p.updatedAt DESC")
    List<Project> findAllByWorkspaceIdWithLead(@Param("workspaceId") UUID workspaceId);

    @Query("SELECT p FROM Project p LEFT JOIN FETCH p.lead JOIN FETCH p.createdBy JOIN FETCH p.workspace "
            + "WHERE p.id = :projectId AND p.workspace.id = :workspaceId")
    Optional<Project> findByIdAndWorkspaceIdWithDetails(
            @Param("projectId") UUID projectId,
            @Param("workspaceId") UUID workspaceId);

    @Query("SELECT p FROM Project p JOIN FETCH p.workspace WHERE p.id = :projectId")
    Optional<Project> findByIdWithWorkspace(@Param("projectId") UUID projectId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Project p JOIN FETCH p.workspace WHERE p.id = :projectId")
    Optional<Project> findByIdForUpdate(@Param("projectId") UUID projectId);

    boolean existsByWorkspaceIdAndProjectKeyIgnoreCase(UUID workspaceId, String projectKey);

    @Modifying
    @Query("UPDATE Project p SET p.lead = NULL WHERE p.workspace.id = :workspaceId AND p.lead.id = :userId")
    int clearLeadForUserInWorkspace(@Param("workspaceId") UUID workspaceId, @Param("userId") UUID userId);

    long countByWorkspaceIdAndStatusNot(UUID workspaceId, ProjectStatus status);
}
