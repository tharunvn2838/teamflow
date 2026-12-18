package com.teamflow.project;

import com.teamflow.task.TaskPriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.util.UUID;

@Getter
@Setter
public class CreateProjectRequest {

    @NotBlank(message = "Project name is required")
    @Size(min = 2, max = 120, message = "Project name must be between 2 and 120 characters")
    private String name;

    @NotBlank(message = "Project key is required")
    @Size(min = 2, max = 12, message = "Project key must be between 2 and 12 characters")
    @Pattern(regexp = "^[A-Za-z][A-Za-z0-9]{1,11}$", message = "Project key must start with a letter and contain only letters/numbers")
    private String projectKey;

    @Size(max = 2000, message = "Description must not exceed 2000 characters")
    private String description;

    private ProjectStatus status = ProjectStatus.ACTIVE;

    private TaskPriority priority = TaskPriority.MEDIUM;

    private UUID leadId;

    private LocalDate startDate;

    private LocalDate dueDate;
}
