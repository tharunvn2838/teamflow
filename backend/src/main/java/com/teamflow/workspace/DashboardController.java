package com.teamflow.workspace;

import com.teamflow.auth.AuthenticatedUser;
import com.teamflow.common.dto.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Operational workspace dashboard summary endpoint.
 */
@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/dashboard")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Dashboard", description = "Workspace operational summary endpoints")
public class DashboardController {

    private final DashboardService dashboardService;

    @GetMapping
    @Operation(summary = "Get workspace dashboard summary metrics, upcoming deadlines, and recent tasks")
    public ResponseEntity<ApiResponse<DashboardSummaryResponse>> getDashboardSummary(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId) {
        return ResponseEntity.ok(ApiResponse.ok(
                dashboardService.getWorkspaceSummary(workspaceId, principal.userId())));
    }
}
