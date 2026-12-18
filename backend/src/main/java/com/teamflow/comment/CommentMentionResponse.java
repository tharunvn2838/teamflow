package com.teamflow.comment;

import lombok.Builder;
import lombok.Getter;

import java.util.UUID;

@Getter
@Builder
public class CommentMentionResponse {

    private final UUID userId;
    private final String fullName;
    private final String email;
}
