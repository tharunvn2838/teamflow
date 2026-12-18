package com.teamflow.task;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class MoveTaskRequest {

    @NotNull(message = "Target status is required")
    private TaskStatus targetStatus;

    @NotNull(message = "Target index is required")
    @Min(value = 0, message = "Target index cannot be negative")
    private Integer targetIndex;

    private Long version;
}
