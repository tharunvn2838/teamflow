package com.teamflow.comment;

import com.teamflow.auth.AuthenticatedUser;
import com.teamflow.common.dto.ApiResponse;
import com.teamflow.common.dto.PageResponse;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * REST endpoints for threaded task comments and workspace member @mentions.
 */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Task Comments", description = "Task discussions, threaded replies, moderation, and @mentions")
public class TaskCommentController {

    private final TaskCommentService commentService;

    @GetMapping("/tasks/{taskId}/comments")
    @Operation(summary = "List paginated threaded comments on a task")
    public ResponseEntity<ApiResponse<PageResponse<CommentResponse>>> listComments(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID taskId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ResponseEntity.ok(ApiResponse.ok(
                commentService.listComments(taskId, principal.userId(), page, size)));
    }

    @PostMapping("/tasks/{taskId}/comments")
    @Operation(summary = "Add a comment or reply to a task (MEMBER+)")
    public ResponseEntity<ApiResponse<CommentResponse>> createComment(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID taskId,
            @Valid @RequestBody CreateCommentRequest request) {
        CommentResponse created = commentService.createComment(taskId, principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Comment posted", created));
    }

    @PatchMapping("/comments/{commentId}")
    @Operation(summary = "Edit own comment")
    public ResponseEntity<ApiResponse<CommentResponse>> updateComment(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID commentId,
            @Valid @RequestBody UpdateCommentRequest request) {
        CommentResponse updated = commentService.updateComment(commentId, principal.userId(), request);
        return ResponseEntity.ok(ApiResponse.ok("Comment updated", updated));
    }

    @DeleteMapping("/comments/{commentId}")
    @Operation(summary = "Delete own comment or moderate comment (ADMIN/OWNER)")
    public ResponseEntity<ApiResponse<Void>> deleteComment(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID commentId) {
        commentService.deleteComment(commentId, principal.userId());
        return ResponseEntity.ok(ApiResponse.ok("Comment deleted", null));
    }
}
