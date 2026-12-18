package com.teamflow.workspace;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
public class TransferOwnershipRequest {

    @NotNull(message = "Target member ID is required")
    private UUID targetMemberId;
}
