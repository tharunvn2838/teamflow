package com.teamflow.activity;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface ActivityEventRepository extends JpaRepository<ActivityEvent, UUID> {

    @Query(
            value = "SELECT a FROM ActivityEvent a LEFT JOIN FETCH a.actor "
                    + "WHERE a.workspace.id = :workspaceId "
                    + "AND (:actionType IS NULL OR a.actionType = :actionType) "
                    + "ORDER BY a.createdAt DESC",
            countQuery = "SELECT COUNT(a) FROM ActivityEvent a "
                    + "WHERE a.workspace.id = :workspaceId "
                    + "AND (:actionType IS NULL OR a.actionType = :actionType)")
    Page<ActivityEvent> findByWorkspaceId(
            @Param("workspaceId") UUID workspaceId,
            @Param("actionType") String actionType,
            Pageable pageable);

    @Query(
            value = "SELECT a FROM ActivityEvent a LEFT JOIN FETCH a.actor "
                    + "WHERE a.projectId = :projectId "
                    + "AND (:actionType IS NULL OR a.actionType = :actionType) "
                    + "ORDER BY a.createdAt DESC",
            countQuery = "SELECT COUNT(a) FROM ActivityEvent a "
                    + "WHERE a.projectId = :projectId "
                    + "AND (:actionType IS NULL OR a.actionType = :actionType)")
    Page<ActivityEvent> findByProjectId(
            @Param("projectId") UUID projectId,
            @Param("actionType") String actionType,
            Pageable pageable);

    @Query(
            value = "SELECT a FROM ActivityEvent a LEFT JOIN FETCH a.actor "
                    + "WHERE a.taskId = :taskId "
                    + "AND (:actionType IS NULL OR a.actionType = :actionType) "
                    + "ORDER BY a.createdAt DESC",
            countQuery = "SELECT COUNT(a) FROM ActivityEvent a "
                    + "WHERE a.taskId = :taskId "
                    + "AND (:actionType IS NULL OR a.actionType = :actionType)")
    Page<ActivityEvent> findByTaskId(
            @Param("taskId") UUID taskId,
            @Param("actionType") String actionType,
            Pageable pageable);
}
