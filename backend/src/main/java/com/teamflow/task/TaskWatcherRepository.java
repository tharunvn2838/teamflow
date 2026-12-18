package com.teamflow.task;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface TaskWatcherRepository extends JpaRepository<TaskWatcher, TaskWatcherId> {

    @Query("SELECT w FROM TaskWatcher w JOIN FETCH w.user u "
            + "WHERE w.task.id = :taskId "
            + "AND EXISTS (SELECT m.id FROM WorkspaceMember m WHERE m.workspace.id = :workspaceId AND m.user.id = u.id) "
            + "ORDER BY w.createdAt ASC")
    List<TaskWatcher> findActiveByTaskIdAndWorkspaceId(
            @Param("taskId") UUID taskId,
            @Param("workspaceId") UUID workspaceId);

    boolean existsByIdTaskIdAndIdUserId(UUID taskId, UUID userId);

    @Modifying
    @Query("DELETE FROM TaskWatcher w WHERE w.id.taskId = :taskId AND w.id.userId = :userId")
    void deleteByTaskIdAndUserId(@Param("taskId") UUID taskId, @Param("userId") UUID userId);

    @Modifying
    @Query("DELETE FROM TaskWatcher w WHERE w.workspace.id = :workspaceId AND w.id.userId = :userId")
    void deleteAllByWorkspaceIdAndUserId(
            @Param("workspaceId") UUID workspaceId,
            @Param("userId") UUID userId);
}
