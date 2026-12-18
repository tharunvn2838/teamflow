package com.teamflow.activity;

import com.teamflow.auth.AuthenticatedUser;
import com.teamflow.common.dto.ApiResponse;
import com.teamflow.common.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Endpoints for chronological workspace, project, and task activity feeds.
 */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Activity", description = "Structured activity feeds across workspaces, projects, and tasks")
public class ActivityController {

    private final ActivityEventService activityEventService;

    @GetMapping("/workspaces/{workspaceId}/activity")
    @Operation(summary = "Get paginated activity events for a workspace")
    public ResponseEntity<ApiResponse<PageResponse<ActivityEventResponse>>> getWorkspaceActivity(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId,
            @RequestParam(required = false) String actionType,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ResponseEntity.ok(ApiResponse.ok(activityEventService.getWorkspaceActivity(
                workspaceId, principal.userId(), actionType, page, size)));
    }

    @GetMapping("/projects/{projectId}/activity")
    @Operation(summary = "Get paginated activity events for a project")
    public ResponseEntity<ApiResponse<PageResponse<ActivityEventResponse>>> getProjectActivity(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID projectId,
            @RequestParam(required = false) String actionType,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ResponseEntity.ok(ApiResponse.ok(activityEventService.getProjectActivity(
                projectId, principal.userId(), actionType, page, size)));
    }

    @GetMapping("/tasks/{taskId}/activity")
    @Operation(summary = "Get paginated activity events for a task")
    public ResponseEntity<ApiResponse<PageResponse<ActivityEventResponse>>> getTaskActivity(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID taskId,
            @RequestParam(required = false) String actionType,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ResponseEntity.ok(ApiResponse.ok(activityEventService.getTaskActivity(
                taskId, principal.userId(), actionType, page, size)));
    }
}
