package com.teamflow.comment;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface CommentMentionRepository extends JpaRepository<CommentMention, CommentMentionId> {

    @Query("SELECT m FROM CommentMention m JOIN FETCH m.mentionedUser "
            + "WHERE m.comment.id IN :commentIds ORDER BY m.createdAt ASC")
    List<CommentMention> findAllByCommentIdIn(@Param("commentIds") List<UUID> commentIds);

    @Modifying
    @Query("DELETE FROM CommentMention m WHERE m.id.commentId = :commentId")
    void deleteAllByCommentId(@Param("commentId") UUID commentId);
}
