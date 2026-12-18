package com.teamflow.project;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProjectMilestoneRepository extends JpaRepository<ProjectMilestone, UUID> {

    @EntityGraph(attributePaths = {"project", "workspace", "createdBy"})
    List<ProjectMilestone> findAllByProjectIdOrderByTargetDateAscCreatedAtAsc(UUID projectId);

    @EntityGraph(attributePaths = {"project", "workspace", "createdBy"})
    @Query("SELECT m FROM ProjectMilestone m WHERE m.id = :milestoneId")
    Optional<ProjectMilestone> findByIdWithDetails(@Param("milestoneId") UUID milestoneId);

    @EntityGraph(attributePaths = {"project", "workspace", "createdBy"})
    @Query("SELECT m FROM ProjectMilestone m WHERE m.workspace.id = :workspaceId "
            + "AND (:projectId IS NULL OR m.project.id = :projectId) "
            + "AND m.targetDate >= :from AND m.targetDate <= :to "
            + "ORDER BY m.targetDate ASC, m.createdAt ASC")
    List<ProjectMilestone> findForCalendar(
            @Param("workspaceId") UUID workspaceId,
            @Param("projectId") UUID projectId,
            @Param("from") LocalDate from,
            @Param("to") LocalDate to);

    @EntityGraph(attributePaths = {"project", "workspace", "createdBy"})
    @Query("SELECT m FROM ProjectMilestone m WHERE m.workspace.id = :workspaceId "
            + "AND (:projectId IS NULL OR m.project.id = :projectId) "
            + "AND m.completed = false AND m.targetDate >= :today "
            + "ORDER BY m.targetDate ASC")
    List<ProjectMilestone> findUpcomingByWorkspace(
            @Param("workspaceId") UUID workspaceId,
            @Param("projectId") UUID projectId,
            @Param("today") LocalDate today);
}
