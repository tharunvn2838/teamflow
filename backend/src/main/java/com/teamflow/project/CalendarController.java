package com.teamflow.project;

import com.teamflow.auth.AuthenticatedUser;
import com.teamflow.common.dto.ApiResponse;
import com.teamflow.common.dto.PageResponse;
import com.teamflow.task.TaskPriority;
import com.teamflow.task.TaskResponse;
import com.teamflow.task.TaskService;
import com.teamflow.task.TaskStatus;
import com.teamflow.workspace.WorkspaceAuthorizationService;
import com.teamflow.workspace.WorkspacePermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/**
 * Workspace calendar endpoint aggregating tasks with due dates and project milestones.
 */
@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/calendar")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Calendar", description = "Calendar tasks and project milestones scoped to a workspace")
public class CalendarController {

    private final TaskService taskService;
    private final ProjectMilestoneRepository milestoneRepository;
    private final WorkspaceAuthorizationService authorizationService;

    @GetMapping
    @Operation(summary = "Get calendar tasks and milestones within a date window")
    public ResponseEntity<ApiResponse<CalendarResponse>> getCalendar(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) UUID assigneeId,
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(required = false) TaskPriority priority) {
        authorizationService.requirePermission(
                workspaceId, principal.userId(), WorkspacePermission.WORKSPACE_READ);

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate startDate = from != null ? from : today.withDayOfMonth(1);
        LocalDate endDate = to != null ? to : startDate.plusMonths(1).minusDays(1);

        PageResponse<TaskResponse> taskPage = taskService.listWorkspaceTasks(
                workspaceId,
                principal.userId(),
                projectId,
                null,
                status,
                priority,
                assigneeId,
                false,
                startDate,
                endDate,
                null,
                0,
                100,
                "dueDate",
                "asc");

        List<MilestoneResponse> milestones = milestoneRepository
                .findForCalendar(workspaceId, projectId, startDate, endDate)
                .stream()
                .map(MilestoneService::toResponse)
                .toList();

        return ResponseEntity.ok(ApiResponse.ok(CalendarResponse.builder()
                .from(startDate)
                .to(endDate)
                .tasks(taskPage.getItems())
                .milestones(milestones)
                .build()));
    }
}
