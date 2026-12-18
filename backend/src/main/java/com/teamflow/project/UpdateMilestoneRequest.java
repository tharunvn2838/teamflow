package com.teamflow.project;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
public class UpdateMilestoneRequest {

    @Size(max = 160, message = "Title must not exceed 160 characters")
    private String title;

    @Size(max = 2000, message = "Description must not exceed 2000 characters")
    private String description;

    private LocalDate targetDate;
    private Boolean completed;
}
