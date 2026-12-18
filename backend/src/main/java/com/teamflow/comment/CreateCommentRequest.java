package com.teamflow.comment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.List;
import java.util.UUID;

@Getter
@Setter
public class CreateCommentRequest {

    @NotBlank(message = "Comment body cannot be empty")
    @Size(max = 5000, message = "Comment cannot exceed 5000 characters")
    private String body;

    private UUID parentCommentId;

    private List<UUID> mentionedUserIds;
}
