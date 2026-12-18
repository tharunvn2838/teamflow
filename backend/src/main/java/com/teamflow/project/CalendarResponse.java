package com.teamflow.project;

import com.teamflow.task.TaskResponse;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDate;
import java.util.List;

@Getter
@Builder
public class CalendarResponse {

    private final LocalDate from;
    private final LocalDate to;
    private final List<TaskResponse> tasks;
    private final List<MilestoneResponse> milestones;
}
