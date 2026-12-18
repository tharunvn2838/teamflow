package com.teamflow.project;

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
 * REST endpoints for project milestones.
 */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Milestones", description = "Project milestone scheduling and completion tracking")
public class MilestoneController {

    private final MilestoneService milestoneService;

    @GetMapping("/projects/{projectId}/milestones")
    @Operation(summary = "List milestones for a project ordered by target date")
    public ResponseEntity<ApiResponse<List<MilestoneResponse>>> listMilestones(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID projectId) {
        return ResponseEntity.ok(ApiResponse.ok(
                milestoneService.listProjectMilestones(projectId, principal.userId())));
    }

    @PostMapping("/projects/{projectId}/milestones")
    @Operation(summary = "Create a project milestone (ADMIN+)")
    public ResponseEntity<ApiResponse<MilestoneResponse>> createMilestone(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID projectId,
            @Valid @RequestBody CreateMilestoneRequest request) {
        MilestoneResponse created = milestoneService.createMilestone(
                projectId, principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Milestone created", created));
    }

    @PatchMapping("/milestones/{milestoneId}")
    @Operation(summary = "Update milestone title, date, or completion status (ADMIN+)")
    public ResponseEntity<ApiResponse<MilestoneResponse>> updateMilestone(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID milestoneId,
            @Valid @RequestBody UpdateMilestoneRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Milestone updated",
                milestoneService.updateMilestone(milestoneId, principal.userId(), request)));
    }

    @DeleteMapping("/milestones/{milestoneId}")
    @Operation(summary = "Delete a project milestone (ADMIN+)")
    public ResponseEntity<ApiResponse<Void>> deleteMilestone(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID milestoneId) {
        milestoneService.deleteMilestone(milestoneId, principal.userId());
        return ResponseEntity.ok(ApiResponse.ok("Milestone deleted", null));
    }
}
