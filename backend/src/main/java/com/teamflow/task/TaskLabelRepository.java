package com.teamflow.task;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface TaskLabelRepository extends JpaRepository<TaskLabel, TaskLabelId> {

    @Query("SELECT tl FROM TaskLabel tl JOIN FETCH tl.label WHERE tl.task.id IN :taskIds")
    List<TaskLabel> findAllByTaskIdsWithLabel(@Param("taskIds") Collection<UUID> taskIds);

    @Query("SELECT tl FROM TaskLabel tl JOIN FETCH tl.label WHERE tl.task.id = :taskId")
    List<TaskLabel> findAllByTaskIdWithLabel(@Param("taskId") UUID taskId);

    @Modifying
    @Query("DELETE FROM TaskLabel tl WHERE tl.task.id = :taskId")
    void deleteAllByTaskId(@Param("taskId") UUID taskId);

    @Modifying
    @Query("DELETE FROM TaskLabel tl WHERE tl.task.id = :taskId AND tl.label.id = :labelId")
    void deleteByTaskIdAndLabelId(@Param("taskId") UUID taskId, @Param("labelId") UUID labelId);
}
