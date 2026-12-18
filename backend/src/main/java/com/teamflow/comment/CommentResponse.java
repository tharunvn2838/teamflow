package com.teamflow.comment;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Getter
@Builder
public class CommentResponse {

    private final UUID id;
    private final UUID taskId;
    private final UUID workspaceId;
    private final UUID parentCommentId;
    private final UUID authorId;
    private final String authorName;
    private final String authorAvatarUrl;
    private final String body;
    private final boolean edited;
    private final Instant editedAt;
    private final Long version;
    private final Instant createdAt;
    private final Instant updatedAt;
    private final List<CommentMentionResponse> mentions;
    private final List<CommentResponse> replies;
}
