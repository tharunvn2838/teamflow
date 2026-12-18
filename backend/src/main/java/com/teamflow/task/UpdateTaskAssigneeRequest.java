package com.teamflow.task;

import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
public class UpdateTaskAssigneeRequest {

    private UUID assigneeId;
}
