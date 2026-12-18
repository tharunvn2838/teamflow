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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * REST endpoints for recipients to view, accept, or decline workspace invitations.
 */
@RestController
@RequestMapping("/api/v1/invitations")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Invitations", description = "Recipient workspace invitation preview, acceptance, and decline endpoints")
public class InvitationController {

    private final WorkspaceInvitationService invitationService;

    @GetMapping("/me")
    @Operation(summary = "List pending workspace invitations addressed to the current user")
    public ResponseEntity<ApiResponse<List<WorkspaceInvitationResponse>>> listMyPendingInvitations(
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return ResponseEntity.ok(ApiResponse.ok(
                invitationService.listMyPendingInvitations(principal.userId())));
    }

    @GetMapping("/{token}")
    @Operation(summary = "Preview a workspace invitation by token")
    public ResponseEntity<ApiResponse<InvitationPreviewResponse>> previewInvitation(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable String token) {
        return ResponseEntity.ok(ApiResponse.ok(
                invitationService.previewInvitation(token, principal.userId())));
    }

    @PostMapping("/{token}/accept")
    @Operation(summary = "Accept a workspace invitation using its token")
    public ResponseEntity<ApiResponse<WorkspaceResponse>> acceptInvitationByToken(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable String token) {
        WorkspaceResponse joined = invitationService.acceptInvitationByToken(token, principal.userId());
        return ResponseEntity.ok(ApiResponse.ok("Invitation accepted", joined));
    }

    @PostMapping("/{token}/decline")
    @Operation(summary = "Decline a workspace invitation using its token")
    public ResponseEntity<ApiResponse<Void>> declineInvitationByToken(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable String token) {
        invitationService.declineInvitationByToken(token, principal.userId());
        return ResponseEntity.ok(ApiResponse.ok("Invitation declined", null));
    }

    @PostMapping("/id/{invitationId}/accept")
    @Operation(summary = "Accept one of the current user's pending invitations by ID")
    public ResponseEntity<ApiResponse<WorkspaceResponse>> acceptInvitationById(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID invitationId) {
        WorkspaceResponse joined = invitationService.acceptInvitationById(invitationId, principal.userId());
        return ResponseEntity.ok(ApiResponse.ok("Invitation accepted", joined));
    }

    @PostMapping("/id/{invitationId}/decline")
    @Operation(summary = "Decline one of the current user's pending invitations by ID")
    public ResponseEntity<ApiResponse<Void>> declineInvitationById(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID invitationId) {
        invitationService.declineInvitationById(invitationId, principal.userId());
        return ResponseEntity.ok(ApiResponse.ok("Invitation declined", null));
    }
}
