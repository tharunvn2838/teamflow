package com.teamflow.task;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
public class UpdateTaskDueDateRequest {

    private LocalDate dueDate;
    private Long version;
}
