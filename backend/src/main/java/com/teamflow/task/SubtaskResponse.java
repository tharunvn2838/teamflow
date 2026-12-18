package com.teamflow.task;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
public class SubtaskResponse {

    private final UUID id;
    private final UUID taskId;
    private final String title;
    private final boolean completed;
    private final int position;
    private final Instant createdAt;
    private final Instant updatedAt;
}
