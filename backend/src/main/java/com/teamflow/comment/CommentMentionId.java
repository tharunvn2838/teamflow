package com.teamflow.comment;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.io.Serializable;
import java.util.UUID;

@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class CommentMentionId implements Serializable {

    @Column(name = "comment_id", nullable = false)
    private UUID commentId;

    @Column(name = "mentioned_user_id", nullable = false)
    private UUID mentionedUserId;
}
