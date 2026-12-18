package com.teamflow.task;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
public class LabelResponse {

    private final UUID id;
    private final UUID workspaceId;
    private final String name;
    private final String color;
    private final Instant createdAt;
}
