package com.teamflow.workspace;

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
 * REST endpoints for multi-tenant workspaces, members, invitations, and audit trails.
 */
@RestController
@RequestMapping("/api/v1/workspaces")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Workspaces", description = "Multi-tenant workspace management, RBAC members, and invitations")
public class WorkspaceController {

    private final WorkspaceService workspaceService;
    private final WorkspaceInvitationService invitationService;
    private final WorkspaceAuditService auditService;

    @PostMapping
    @Operation(summary = "Create a new workspace owned by the current user")
    public ResponseEntity<ApiResponse<WorkspaceResponse>> createWorkspace(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody CreateWorkspaceRequest request) {
        WorkspaceResponse created = workspaceService.createWorkspace(principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Workspace created", created));
    }

    @GetMapping
    @Operation(summary = "List workspaces belonging to the authenticated user")
    public ResponseEntity<ApiResponse<List<WorkspaceResponse>>> listUserWorkspaces(
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return ResponseEntity.ok(ApiResponse.ok(workspaceService.listUserWorkspaces(principal.userId())));
    }

    @GetMapping("/{workspaceId}")
    @Operation(summary = "Get workspace details (requires workspace membership)")
    public ResponseEntity<ApiResponse<WorkspaceResponse>> getWorkspace(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId) {
        return ResponseEntity.ok(ApiResponse.ok(
                workspaceService.getWorkspace(workspaceId, principal.userId())));
    }

    @PatchMapping("/{workspaceId}")
    @Operation(summary = "Update workspace name, description, and settings (OWNER/ADMIN)")
    public ResponseEntity<ApiResponse<WorkspaceResponse>> updateWorkspace(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId,
            @Valid @RequestBody UpdateWorkspaceRequest request) {
        WorkspaceResponse updated = workspaceService.updateWorkspace(
                workspaceId, principal.userId(), request);
        return ResponseEntity.ok(ApiResponse.ok("Workspace updated", updated));
    }

    @DeleteMapping("/{workspaceId}")
    @Operation(summary = "Delete a workspace permanently (OWNER only)")
    public ResponseEntity<ApiResponse<Void>> deleteWorkspace(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId) {
        workspaceService.deleteWorkspace(workspaceId, principal.userId());
        return ResponseEntity.ok(ApiResponse.ok("Workspace deleted", null));
    }

    @PostMapping("/{workspaceId}/leave")
    @Operation(summary = "Leave a workspace (blocked if sole OWNER)")
    public ResponseEntity<ApiResponse<Void>> leaveWorkspace(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId) {
        workspaceService.leaveWorkspace(workspaceId, principal.userId());
        return ResponseEntity.ok(ApiResponse.ok("Left workspace", null));
    }

    @GetMapping("/{workspaceId}/members")
    @Operation(summary = "List all members in a workspace")
    public ResponseEntity<ApiResponse<List<WorkspaceMemberResponse>>> listMembers(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId) {
        return ResponseEntity.ok(ApiResponse.ok(
                workspaceService.listMembers(workspaceId, principal.userId())));
    }

    @PatchMapping("/{workspaceId}/members/{memberId}/role")
    @Operation(summary = "Change a member's workspace role (enforces anti-escalation rules)")
    public ResponseEntity<ApiResponse<WorkspaceMemberResponse>> updateMemberRole(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId,
            @PathVariable UUID memberId,
            @Valid @RequestBody UpdateMemberRoleRequest request) {
        WorkspaceMemberResponse updated = workspaceService.updateMemberRole(
                workspaceId, principal.userId(), memberId, request);
        return ResponseEntity.ok(ApiResponse.ok("Member role updated", updated));
    }

    @DeleteMapping("/{workspaceId}/members/{memberId}")
    @Operation(summary = "Remove a member from a workspace")
    public ResponseEntity<ApiResponse<Void>> removeMember(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId,
            @PathVariable UUID memberId) {
        workspaceService.removeMember(workspaceId, principal.userId(), memberId);
        return ResponseEntity.ok(ApiResponse.ok("Member removed", null));
    }

    @PostMapping("/{workspaceId}/transfer-ownership")
    @Operation(summary = "Transfer workspace ownership to another member (OWNER only)")
    public ResponseEntity<ApiResponse<WorkspaceResponse>> transferOwnership(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId,
            @Valid @RequestBody TransferOwnershipRequest request) {
        WorkspaceResponse updated = workspaceService.transferOwnership(
                workspaceId, principal.userId(), request);
        return ResponseEntity.ok(ApiResponse.ok("Workspace ownership transferred", updated));
    }

    @GetMapping("/{workspaceId}/audit-logs")
    @Operation(summary = "List recent workspace membership and configuration audit events (OWNER/ADMIN)")
    public ResponseEntity<ApiResponse<List<WorkspaceAuditLogResponse>>> listAuditLogs(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId) {
        return ResponseEntity.ok(ApiResponse.ok(
                auditService.listRecentLogs(workspaceId, principal.userId())));
    }

    @PostMapping("/{workspaceId}/invitations")
    @Operation(summary = "Invite a user to the workspace by email")
    public ResponseEntity<ApiResponse<WorkspaceInvitationResponse>> inviteMember(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId,
            @Valid @RequestBody InviteMemberRequest request) {
        WorkspaceInvitationResponse created = invitationService.inviteMember(
                workspaceId, principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Invitation sent", created));
    }

    @GetMapping("/{workspaceId}/invitations")
    @Operation(summary = "List pending invitations for a workspace")
    public ResponseEntity<ApiResponse<List<WorkspaceInvitationResponse>>> listWorkspaceInvitations(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId) {
        return ResponseEntity.ok(ApiResponse.ok(
                invitationService.listWorkspaceInvitations(workspaceId, principal.userId())));
    }

    @PostMapping("/{workspaceId}/invitations/{invitationId}/resend")
    @Operation(summary = "Resend a workspace invitation with a fresh expiration token")
    public ResponseEntity<ApiResponse<WorkspaceInvitationResponse>> resendInvitation(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId,
            @PathVariable UUID invitationId) {
        WorkspaceInvitationResponse updated = invitationService.resendInvitation(
                workspaceId, principal.userId(), invitationId);
        return ResponseEntity.ok(ApiResponse.ok("Invitation resent", updated));
    }

    @DeleteMapping("/{workspaceId}/invitations/{invitationId}")
    @Operation(summary = "Revoke a pending workspace invitation")
    public ResponseEntity<ApiResponse<Void>> revokeInvitation(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId,
            @PathVariable UUID invitationId) {
        invitationService.revokeInvitation(workspaceId, principal.userId(), invitationId);
        return ResponseEntity.ok(ApiResponse.ok("Invitation revoked", null));
    }
}
