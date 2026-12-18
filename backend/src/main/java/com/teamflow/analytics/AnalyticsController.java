package com.teamflow.analytics;

import com.teamflow.analytics.AnalyticsDtos.AnalyticsOverviewResponse;
import com.teamflow.analytics.AnalyticsDtos.ProjectAnalyticsResponse;
import com.teamflow.analytics.AnalyticsDtos.TaskAnalyticsResponse;
import com.teamflow.analytics.AnalyticsDtos.TrendAnalyticsResponse;
import com.teamflow.analytics.AnalyticsDtos.WorkloadAnalyticsResponse;
import com.teamflow.auth.AuthenticatedUser;
import com.teamflow.common.dto.ApiResponse;
import com.teamflow.task.TaskPriority;
import com.teamflow.task.TaskStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Workspace-scoped analytics aggregations and CSV report download endpoints.
 */
@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Analytics & Reports", description = "Real-data workspace analytics and formula-safe CSV exports")
public class AnalyticsController {

    private final AnalyticsService analyticsService;
    private final CsvExportService csvExportService;

    @GetMapping("/analytics/overview")
    @Operation(summary = "Get unified analytics overview (tasks, projects, workload, trends)")
    public ResponseEntity<ApiResponse<AnalyticsOverviewResponse>> getOverview(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) UUID assigneeId,
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(required = false) TaskPriority priority,
            @RequestParam(defaultValue = "false") boolean includeArchived) {
        return ResponseEntity.ok(ApiResponse.ok(analyticsService.getOverview(
                workspaceId, principal.userId(),
                buildFilter(from, to, projectId, assigneeId, status, priority, includeArchived))));
    }

    @GetMapping("/analytics/tasks")
    @Operation(summary = "Get task status and priority distributions")
    public ResponseEntity<ApiResponse<TaskAnalyticsResponse>> getTaskAnalytics(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) UUID assigneeId,
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(required = false) TaskPriority priority,
            @RequestParam(defaultValue = "false") boolean includeArchived) {
        return ResponseEntity.ok(ApiResponse.ok(analyticsService.getTaskAnalytics(
                workspaceId, principal.userId(),
                buildFilter(from, to, projectId, assigneeId, status, priority, includeArchived))));
    }

    @GetMapping("/analytics/projects")
    @Operation(summary = "Get project completion rates and upcoming milestones")
    public ResponseEntity<ApiResponse<ProjectAnalyticsResponse>> getProjectAnalytics(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) UUID assigneeId,
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(required = false) TaskPriority priority,
            @RequestParam(defaultValue = "false") boolean includeArchived) {
        return ResponseEntity.ok(ApiResponse.ok(analyticsService.getProjectAnalytics(
                workspaceId, principal.userId(),
                buildFilter(from, to, projectId, assigneeId, status, priority, includeArchived))));
    }

    @GetMapping("/analytics/workload")
    @Operation(summary = "Get member workload distribution across workspace tasks")
    public ResponseEntity<ApiResponse<WorkloadAnalyticsResponse>> getWorkloadAnalytics(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) UUID assigneeId,
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(required = false) TaskPriority priority,
            @RequestParam(defaultValue = "false") boolean includeArchived) {
        return ResponseEntity.ok(ApiResponse.ok(analyticsService.getWorkloadAnalytics(
                workspaceId, principal.userId(),
                buildFilter(from, to, projectId, assigneeId, status, priority, includeArchived))));
    }

    @GetMapping("/analytics/trends")
    @Operation(summary = "Get daily task creation/completion trends and average cycle time")
    public ResponseEntity<ApiResponse<TrendAnalyticsResponse>> getTrendAnalytics(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) UUID assigneeId,
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(required = false) TaskPriority priority,
            @RequestParam(defaultValue = "false") boolean includeArchived) {
        return ResponseEntity.ok(ApiResponse.ok(analyticsService.getTrendAnalytics(
                workspaceId, principal.userId(),
                buildFilter(from, to, projectId, assigneeId, status, priority, includeArchived))));
    }

    @GetMapping(value = "/reports/tasks", produces = "text/csv")
    @Operation(summary = "Download authorized workspace task report as CSV")
    public ResponseEntity<byte[]> exportTasksReport(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId,
            @RequestParam(defaultValue = "FILTERED") CsvExportService.TaskReportType reportType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) UUID assigneeId,
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(required = false) TaskPriority priority,
            @RequestParam(defaultValue = "false") boolean includeArchived) {
        String csv = csvExportService.exportTaskReportCsv(
                workspaceId, principal.userId(),
                buildFilter(from, to, projectId, assigneeId, status, priority, includeArchived),
                reportType);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"teamflow-tasks-report.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping(value = "/reports/workload", produces = "text/csv")
    @Operation(summary = "Download authorized team workload report as CSV")
    public ResponseEntity<byte[]> exportWorkloadReport(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) UUID assigneeId,
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(required = false) TaskPriority priority,
            @RequestParam(defaultValue = "false") boolean includeArchived) {
        String csv = csvExportService.exportWorkloadReportCsv(
                workspaceId, principal.userId(),
                buildFilter(from, to, projectId, assigneeId, status, priority, includeArchived));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"teamflow-workload-report.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    private AnalyticsFilter buildFilter(
            LocalDate from,
            LocalDate to,
            UUID projectId,
            UUID assigneeId,
            TaskStatus status,
            TaskPriority priority,
            boolean includeArchived) {
        return AnalyticsFilter.builder()
                .from(from)
                .to(to)
                .projectId(projectId)
                .assigneeId(assigneeId)
                .status(status)
                .priority(priority)
                .includeArchived(includeArchived)
                .build();
    }
}
