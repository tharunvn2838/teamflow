package com.teamflow.task;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TaskRepository extends JpaRepository<Task, UUID>, JpaSpecificationExecutor<Task> {

    @Override
    @EntityGraph(attributePaths = {"project", "creator", "assignee", "workspace"})
    Page<Task> findAll(Specification<Task> spec, Pageable pageable);

    @Query("SELECT t FROM Task t "
            + "JOIN FETCH t.project "
            + "JOIN FETCH t.creator "
            + "JOIN FETCH t.workspace "
            + "LEFT JOIN FETCH t.assignee "
            + "WHERE t.id = :taskId")
    Optional<Task> findByIdWithDetails(@Param("taskId") UUID taskId);

    @Query("SELECT t FROM Task t WHERE t.project.id = :projectId AND t.status = :status "
            + "AND t.id <> :excludeTaskId ORDER BY t.position ASC, t.id ASC")
    List<Task> findColumnSiblingsForMove(
            @Param("projectId") UUID projectId,
            @Param("status") TaskStatus status,
            @Param("excludeTaskId") UUID excludeTaskId);

    long countByWorkspaceId(UUID workspaceId);

    long countByWorkspaceIdAndStatus(UUID workspaceId, TaskStatus status);

    long countByWorkspaceIdAndAssigneeId(UUID workspaceId, UUID assigneeId);

    @Query("SELECT COUNT(t.id) FROM Task t WHERE t.workspace.id = :workspaceId "
            + "AND t.dueDate IS NOT NULL AND t.dueDate < :today AND t.status <> 'DONE'")
    long countOverdueByWorkspaceId(@Param("workspaceId") UUID workspaceId, @Param("today") LocalDate today);

    @EntityGraph(attributePaths = {"project", "creator", "assignee", "workspace"})
    @Query("SELECT t FROM Task t WHERE t.workspace.id = :workspaceId "
            + "AND t.dueDate IS NOT NULL AND t.dueDate >= :today AND t.dueDate <= :until "
            + "AND t.status <> 'DONE' ORDER BY t.dueDate ASC, t.priorityRank DESC")
    List<Task> findUpcomingDeadlines(
            @Param("workspaceId") UUID workspaceId,
            @Param("today") LocalDate today,
            @Param("until") LocalDate until,
            Pageable pageable);

    @EntityGraph(attributePaths = {"project", "creator", "assignee", "workspace"})
    @Query("SELECT t FROM Task t WHERE t.workspace.id = :workspaceId ORDER BY t.updatedAt DESC")
    List<Task> findRecentlyUpdated(@Param("workspaceId") UUID workspaceId, Pageable pageable);

    @Query("SELECT t.project.id, t.status, COUNT(t.id) "
            + "FROM Task t WHERE t.project.id IN :projectIds GROUP BY t.project.id, t.status")
    List<Object[]> countStatusByProjectIds(@Param("projectIds") Collection<UUID> projectIds);

    @Modifying
    @Query("UPDATE Task t SET t.assignee = NULL WHERE t.workspace.id = :workspaceId AND t.assignee.id = :userId")
    int unassignAllForUserInWorkspace(@Param("workspaceId") UUID workspaceId, @Param("userId") UUID userId);

    @EntityGraph(attributePaths = {"project", "workspace", "assignee"})
    @Query("SELECT t FROM Task t WHERE t.dueDate IS NOT NULL AND t.status <> 'DONE' "
            + "AND t.assignee IS NOT NULL AND t.dueDate <= :maxDate")
    List<Task> findOpenAssignedWithDueDateUpTo(@Param("maxDate") LocalDate maxDate);

    @EntityGraph(attributePaths = {"project", "creator", "assignee", "workspace"})
    @Query("SELECT t FROM Task t WHERE t.workspace.id = :workspaceId")
    List<Task> findAllForWorkspaceAnalytics(@Param("workspaceId") UUID workspaceId);
}
