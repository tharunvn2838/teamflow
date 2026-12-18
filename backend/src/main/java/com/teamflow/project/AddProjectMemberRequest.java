package com.teamflow.project;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
public class AddProjectMemberRequest {

    @NotNull(message = "User ID is required")
    private UUID userId;
}
