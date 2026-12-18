package com.teamflow.task;

import jakarta.validation.constraints.NotEmpty;
import lombok.Getter;
import lombok.Setter;

import java.util.List;
import java.util.UUID;

@Getter
@Setter
public class ReorderSubtasksRequest {

    @NotEmpty(message = "Subtask ID order list is required")
    private List<UUID> orderedSubtaskIds;
}
