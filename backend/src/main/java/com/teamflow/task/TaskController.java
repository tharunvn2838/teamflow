package com.teamflow.task;

import com.teamflow.auth.AuthenticatedUser;
import com.teamflow.common.dto.ApiResponse;
import com.teamflow.common.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * REST APIs for tasks, search/filtering/pagination, labels, and subtasks.
 */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Tasks", description = "Task CRUD, assignment, search, filtering, sorting, pagination, and subtasks")
public class TaskController {

    private final TaskService taskService;
    private final SubtaskService subtaskService;

    @PostMapping("/projects/{projectId}/tasks")
    @Operation(summary = "Create a new task inside a project (MEMBER+)")
    public ResponseEntity<ApiResponse<TaskResponse>> createTask(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID projectId,
            @Valid @RequestBody CreateTaskRequest request) {
        TaskResponse created = taskService.createTask(projectId, principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Task created", created));
    }

    @GetMapping("/projects/{projectId}/tasks")
    @Operation(summary = "Search, filter, sort, and paginate tasks within a project")
    public ResponseEntity<ApiResponse<PageResponse<TaskResponse>>> listProjectTasks(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID projectId,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(required = false) TaskPriority priority,
            @RequestParam(required = false) UUID assigneeId,
            @RequestParam(required = false) Boolean unassignedOnly,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dueFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dueTo,
            @RequestParam(required = false) List<UUID> labelIds,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir) {
        return ResponseEntity.ok(ApiResponse.ok(taskService.listProjectTasks(
                projectId,
                principal.userId(),
                search,
                status,
                priority,
                assigneeId,
                unassignedOnly,
                dueFrom,
                dueTo,
                labelIds,
                page,
                size,
                sortBy,
                sortDir)));
    }

    @GetMapping("/workspaces/{workspaceId}/tasks")
    @Operation(summary = "Search, filter, sort, and paginate tasks across a workspace")
    public ResponseEntity<ApiResponse<PageResponse<TaskResponse>>> listWorkspaceTasks(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId,
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(required = false) TaskPriority priority,
            @RequestParam(required = false) UUID assigneeId,
            @RequestParam(required = false) Boolean unassignedOnly,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dueFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dueTo,
            @RequestParam(required = false) List<UUID> labelIds,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir) {
        return ResponseEntity.ok(ApiResponse.ok(taskService.listWorkspaceTasks(
                workspaceId,
                principal.userId(),
                projectId,
                search,
                status,
                priority,
                assigneeId,
                unassignedOnly,
                dueFrom,
                dueTo,
                labelIds,
                page,
                size,
                sortBy,
                sortDir)));
    }

    @GetMapping("/tasks/assigned-to-me")
    @Operation(summary = "List tasks assigned to the currently authenticated user")
    public ResponseEntity<ApiResponse<PageResponse<TaskResponse>>> listAssignedToMe(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestParam(required = false) UUID workspaceId,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(required = false) TaskPriority priority,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dueFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dueTo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "dueDate") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir) {
        return ResponseEntity.ok(ApiResponse.ok(taskService.listAssignedToMe(
                principal.userId(),
                workspaceId,
                search,
                status,
                priority,
                dueFrom,
                dueTo,
                page,
                size,
                sortBy,
                sortDir)));
    }

    @GetMapping("/tasks/{taskId}")
    @Operation(summary = "Get full task details")
    public ResponseEntity<ApiResponse<TaskResponse>> getTask(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID taskId) {
        return ResponseEntity.ok(ApiResponse.ok(taskService.getTask(taskId, principal.userId())));
    }

    @PatchMapping("/tasks/{taskId}")
    @Operation(summary = "Update task fields, assignee, status, priority, due date, and labels (MEMBER+)")
    public ResponseEntity<ApiResponse<TaskResponse>> updateTask(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID taskId,
            @Valid @RequestBody UpdateTaskRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Task updated",
                taskService.updateTask(taskId, principal.userId(), request)));
    }

    @PatchMapping("/tasks/{taskId}/status")
    @Operation(summary = "Update task status (MEMBER+)")
    public ResponseEntity<ApiResponse<TaskResponse>> updateTaskStatus(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID taskId,
            @Valid @RequestBody UpdateTaskStatusRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Task status updated",
                taskService.updateTaskStatus(taskId, principal.userId(), request)));
    }

    @PatchMapping("/tasks/{taskId}/move")
    @Operation(summary = "Move a task to another Kanban column or reorder within a column (MEMBER+)")
    public ResponseEntity<ApiResponse<TaskResponse>> moveTask(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID taskId,
            @Valid @RequestBody MoveTaskRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Task moved",
                taskService.moveTask(taskId, principal.userId(), request)));
    }

    @PatchMapping("/tasks/{taskId}/assignee")
    @Operation(summary = "Assign, reassign, or unassign a task (MEMBER+)")
    public ResponseEntity<ApiResponse<TaskResponse>> updateTaskAssignee(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID taskId,
            @Valid @RequestBody UpdateTaskAssigneeRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Task assignee updated",
                taskService.updateTaskAssignee(taskId, principal.userId(), request)));
    }

    @PatchMapping("/tasks/{taskId}/due-date")
    @Operation(summary = "Update or reschedule a task due date (MEMBER+)")
    public ResponseEntity<ApiResponse<TaskResponse>> updateTaskDueDate(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID taskId,
            @RequestBody UpdateTaskDueDateRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Task due date updated",
                taskService.updateTaskDueDate(taskId, principal.userId(), request)));
    }

    @PostMapping("/tasks/{taskId}/labels/{labelId}")
    @Operation(summary = "Attach a workspace label to a task (MEMBER+)")
    public ResponseEntity<ApiResponse<TaskResponse>> attachLabel(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID taskId,
            @PathVariable UUID labelId) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Label attached",
                taskService.attachLabel(taskId, labelId, principal.userId())));
    }

    @DeleteMapping("/tasks/{taskId}/labels/{labelId}")
    @Operation(summary = "Detach a workspace label from a task (MEMBER+)")
    public ResponseEntity<ApiResponse<TaskResponse>> detachLabel(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID taskId,
            @PathVariable UUID labelId) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Label removed",
                taskService.detachLabel(taskId, labelId, principal.userId())));
    }

    @DeleteMapping("/tasks/{taskId}")
    @Operation(summary = "Delete a task permanently (MEMBER+)")
    public ResponseEntity<ApiResponse<Void>> deleteTask(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID taskId) {
        taskService.deleteTask(taskId, principal.userId());
        return ResponseEntity.ok(ApiResponse.ok("Task deleted", null));
    }

    @GetMapping("/tasks/{taskId}/subtasks")
    @Operation(summary = "List ordered subtasks for a task")
    public ResponseEntity<ApiResponse<List<SubtaskResponse>>> listSubtasks(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID taskId) {
        return ResponseEntity.ok(ApiResponse.ok(
                subtaskService.listSubtasks(taskId, principal.userId())));
    }

    @PostMapping("/tasks/{taskId}/subtasks")
    @Operation(summary = "Create a subtask inside a task (MEMBER+)")
    public ResponseEntity<ApiResponse<SubtaskResponse>> createSubtask(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID taskId,
            @Valid @RequestBody CreateSubtaskRequest request) {
        SubtaskResponse created = subtaskService.createSubtask(taskId, principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Subtask created", created));
    }

    @PatchMapping("/tasks/{taskId}/subtasks/{subtaskId}")
    @Operation(summary = "Update a subtask title, completion state, or position (MEMBER+)")
    public ResponseEntity<ApiResponse<SubtaskResponse>> updateSubtask(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID taskId,
            @PathVariable UUID subtaskId,
            @Valid @RequestBody UpdateSubtaskRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Subtask updated",
                subtaskService.updateSubtask(taskId, subtaskId, principal.userId(), request)));
    }

    @PutMapping("/tasks/{taskId}/subtasks/reorder")
    @Operation(summary = "Reorder subtasks within a task (MEMBER+)")
    public ResponseEntity<ApiResponse<List<SubtaskResponse>>> reorderSubtasks(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID taskId,
            @Valid @RequestBody ReorderSubtasksRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Subtasks reordered",
                subtaskService.reorderSubtasks(taskId, principal.userId(), request)));
    }

    @DeleteMapping("/tasks/{taskId}/subtasks/{subtaskId}")
    @Operation(summary = "Delete a subtask (MEMBER+)")
    public ResponseEntity<ApiResponse<Void>> deleteSubtask(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID taskId,
            @PathVariable UUID subtaskId) {
        subtaskService.deleteSubtask(taskId, subtaskId, principal.userId());
        return ResponseEntity.ok(ApiResponse.ok("Subtask deleted", null));
    }
}
