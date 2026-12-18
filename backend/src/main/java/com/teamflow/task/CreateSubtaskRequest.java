package com.teamflow.task;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CreateSubtaskRequest {

    @NotBlank(message = "Subtask title is required")
    @Size(min = 1, max = 200, message = "Subtask title must be between 1 and 200 characters")
    private String title;
}
