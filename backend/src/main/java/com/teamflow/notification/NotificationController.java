package com.teamflow.notification;

import com.teamflow.auth.AuthenticatedUser;
import com.teamflow.common.dto.ApiResponse;
import com.teamflow.common.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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

import java.util.Map;
import java.util.UUID;

/**
 * REST API for user notifications, unread counts, and notification preferences.
 */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Notifications", description = "Notification inbox, unread badges, and notification preferences")
public class NotificationController {

    private final NotificationService notificationService;
    private final NotificationPreferenceService preferenceService;

    @GetMapping("/notifications")
    @Operation(summary = "List paginated notifications for the authenticated user")
    public ResponseEntity<ApiResponse<PageResponse<NotificationResponse>>> listNotifications(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(required = false) NotificationType type,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ResponseEntity.ok(ApiResponse.ok(notificationService.listNotifications(
                principal.userId(), unreadOnly, type, page, size)));
    }

    @GetMapping("/notifications/unread-count")
    @Operation(summary = "Get unread notification count for the authenticated user")
    public ResponseEntity<ApiResponse<Map<String, Long>>> getUnreadCount(
            @AuthenticationPrincipal AuthenticatedUser principal) {
        long unread = notificationService.getUnreadCount(principal.userId());
        return ResponseEntity.ok(ApiResponse.ok(Map.of("unreadCount", unread)));
    }

    @PatchMapping("/notifications/{notificationId}/read")
    @Operation(summary = "Mark a notification as read")
    public ResponseEntity<ApiResponse<NotificationResponse>> markRead(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID notificationId) {
        return ResponseEntity.ok(ApiResponse.ok(
                notificationService.markAsRead(notificationId, principal.userId())));
    }

    @PostMapping("/notifications/read-all")
    @Operation(summary = "Mark all unread notifications as read")
    public ResponseEntity<ApiResponse<Map<String, Integer>>> markAllRead(
            @AuthenticationPrincipal AuthenticatedUser principal) {
        int updated = notificationService.markAllAsRead(principal.userId());
        return ResponseEntity.ok(ApiResponse.ok(Map.of("markedRead", updated)));
    }

    @DeleteMapping("/notifications/{notificationId}")
    @Operation(summary = "Delete a notification owned by the authenticated user")
    public ResponseEntity<ApiResponse<Void>> deleteNotification(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID notificationId) {
        notificationService.deleteNotification(notificationId, principal.userId());
        return ResponseEntity.ok(ApiResponse.ok("Notification deleted", null));
    }

    @GetMapping("/users/me/notification-preferences")
    @Operation(summary = "Get notification preferences for the authenticated user")
    public ResponseEntity<ApiResponse<NotificationPreferenceResponse>> getPreferences(
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return ResponseEntity.ok(ApiResponse.ok(
                preferenceService.getPreferences(principal.userId())));
    }

    @PatchMapping("/users/me/notification-preferences")
    @Operation(summary = "Update notification preferences for the authenticated user")
    public ResponseEntity<ApiResponse<NotificationPreferenceResponse>> updatePreferences(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody UpdateNotificationPreferenceRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Notification preferences updated",
                preferenceService.updatePreferences(principal.userId(), request)));
    }
}
