package com.teamflow.task;

import com.teamflow.auth.AuthenticatedUser;
import com.teamflow.common.dto.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * REST endpoints for task watcher subscriptions.
 */
@RestController
@RequestMapping("/api/v1/tasks/{taskId}")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Task Watchers", description = "Follow and unfollow tasks to receive real-time updates")
public class TaskWatcherController {

    private final TaskWatcherService watcherService;

    @GetMapping("/watchers")
    @Operation(summary = "List active workspace users watching a task")
    public ResponseEntity<ApiResponse<List<WatcherResponse>>> listWatchers(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID taskId) {
        return ResponseEntity.ok(ApiResponse.ok(
                watcherService.listWatchers(taskId, principal.userId())));
    }

    @PostMapping("/watch")
    @Operation(summary = "Follow a task (requires workspace membership)")
    public ResponseEntity<ApiResponse<List<WatcherResponse>>> followTask(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID taskId) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Following task", watcherService.followTask(taskId, principal.userId())));
    }

    @DeleteMapping("/watch")
    @Operation(summary = "Unfollow a task")
    public ResponseEntity<ApiResponse<Void>> unfollowTask(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID taskId) {
        watcherService.unfollowTask(taskId, principal.userId());
        return ResponseEntity.ok(ApiResponse.ok("Unfollowed task", null));
    }
}
