package com.teamflow.task;

import com.teamflow.auth.AuthenticatedUser;
import com.teamflow.common.dto.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Workspace-scoped label management REST APIs.
 */
@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/labels")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Labels", description = "Workspace-scoped task labels")
public class LabelController {

    private final LabelService labelService;

    @GetMapping
    @Operation(summary = "List labels defined in a workspace")
    public ResponseEntity<ApiResponse<List<LabelResponse>>> listLabels(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId) {
        return ResponseEntity.ok(ApiResponse.ok(
                labelService.listLabels(workspaceId, principal.userId())));
    }

    @PostMapping
    @Operation(summary = "Create a workspace label (MEMBER+)")
    public ResponseEntity<ApiResponse<LabelResponse>> createLabel(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId,
            @Valid @RequestBody LabelRequest request) {
        LabelResponse created = labelService.createLabel(workspaceId, principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Label created", created));
    }

    @PatchMapping("/{labelId}")
    @Operation(summary = "Update a workspace label (MEMBER+)")
    public ResponseEntity<ApiResponse<LabelResponse>> updateLabel(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId,
            @PathVariable UUID labelId,
            @Valid @RequestBody LabelRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Label updated",
                labelService.updateLabel(workspaceId, labelId, principal.userId(), request)));
    }

    @DeleteMapping("/{labelId}")
    @Operation(summary = "Delete a workspace label (MEMBER+)")
    public ResponseEntity<ApiResponse<Void>> deleteLabel(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId,
            @PathVariable UUID labelId) {
        labelService.deleteLabel(workspaceId, labelId, principal.userId());
        return ResponseEntity.ok(ApiResponse.ok("Label deleted", null));
    }
}
