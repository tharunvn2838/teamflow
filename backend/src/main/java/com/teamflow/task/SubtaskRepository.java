package com.teamflow.task;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SubtaskRepository extends JpaRepository<Subtask, UUID> {

    List<Subtask> findAllByTaskIdOrderByPositionAscCreatedAtAsc(UUID taskId);

    Optional<Subtask> findByIdAndTaskIdAndWorkspaceId(UUID id, UUID taskId, UUID workspaceId);

    @Query("SELECT COALESCE(MAX(s.position), -1) FROM Subtask s WHERE s.task.id = :taskId")
    int findMaxPositionByTaskId(@Param("taskId") UUID taskId);

    @Query("SELECT s.task.id, COUNT(s.id), COALESCE(SUM(CASE WHEN s.completed = true THEN 1 ELSE 0 END), 0) "
            + "FROM Subtask s WHERE s.task.id IN :taskIds GROUP BY s.task.id")
    List<Object[]> countProgressByTaskIds(@Param("taskIds") Collection<UUID> taskIds);
}
