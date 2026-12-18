package com.teamflow.comment;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TaskCommentRepository extends JpaRepository<TaskComment, UUID> {

    @Query(
            value = "SELECT c FROM TaskComment c JOIN FETCH c.author "
                    + "WHERE c.task.id = :taskId AND c.parentCommentId IS NULL "
                    + "ORDER BY c.createdAt ASC",
            countQuery = "SELECT COUNT(c) FROM TaskComment c "
                    + "WHERE c.task.id = :taskId AND c.parentCommentId IS NULL")
    Page<TaskComment> findTopLevelByTaskId(@Param("taskId") UUID taskId, Pageable pageable);

    @Query("SELECT c FROM TaskComment c JOIN FETCH c.author "
            + "WHERE c.parentCommentId IN :parentIds ORDER BY c.createdAt ASC")
    List<TaskComment> findRepliesByParentIds(@Param("parentIds") List<UUID> parentIds);

    @Query("SELECT c FROM TaskComment c JOIN FETCH c.author JOIN FETCH c.task JOIN FETCH c.workspace "
            + "WHERE c.id = :commentId")
    Optional<TaskComment> findByIdWithDetails(@Param("commentId") UUID commentId);

    long countByTaskId(UUID taskId);
}
