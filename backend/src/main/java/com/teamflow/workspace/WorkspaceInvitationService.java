package com.teamflow.workspace;

import com.teamflow.auth.EmailService;
import com.teamflow.common.exception.BusinessException;
import com.teamflow.common.exception.ResourceNotFoundException;
import com.teamflow.common.util.TokenHashUtils;
import com.teamflow.notification.CollaborationNotifier;
import com.teamflow.user.User;
import com.teamflow.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Manages secure workspace invitations, SHA-256 token verification, expiration, and acceptance.
 */
@Service
@RequiredArgsConstructor
public class WorkspaceInvitationService {

    private static final long INVITATION_EXPIRATION_DAYS = 7L;

    private final WorkspaceInvitationRepository invitationRepository;
    private final WorkspaceMemberRepository memberRepository;
    private final UserRepository userRepository;
    private final WorkspaceAuthorizationService authorizationService;
    private final WorkspaceAuditService auditService;
    private final EmailService emailService;

    @Autowired(required = false)
    private CollaborationNotifier collaborationNotifier;

    @Transactional
    public WorkspaceInvitationResponse inviteMember(
            UUID workspaceId, UUID actorUserId, InviteMemberRequest request) {
        WorkspaceMember actor = authorizationService.requirePermission(
                workspaceId, actorUserId, WorkspacePermission.MEMBER_INVITE);

        WorkspaceRole invitedRole = request.getRole();
        if (invitedRole == WorkspaceRole.OWNER) {
            throw new BusinessException(
                    "Cannot invite a member directly as OWNER",
                    HttpStatus.BAD_REQUEST,
                    "CANNOT_INVITE_AS_OWNER");
        }

        if (actor.getRole() != WorkspaceRole.OWNER && invitedRole == WorkspaceRole.ADMIN) {
            throw new AccessDeniedException(
                    "Only a workspace OWNER can invite members with the ADMIN role");
        }

        String normalizedEmail = request.getEmail().trim().toLowerCase(Locale.ROOT);
        if (memberRepository.existsByWorkspaceIdAndUserEmailIgnoreCase(workspaceId, normalizedEmail)) {
            throw new BusinessException(
                    "This user is already a member of the workspace",
                    HttpStatus.CONFLICT,
                    "ALREADY_WORKSPACE_MEMBER");
        }

        Instant now = Instant.now();
        invitationRepository.findByWorkspaceIdAndEmailIgnoreCaseAndStatus(
                        workspaceId, normalizedEmail, InvitationStatus.PENDING)
                .ifPresent(existing -> {
                    if (existing.isExpired(now)) {
                        existing.setStatus(InvitationStatus.EXPIRED);
                        invitationRepository.saveAndFlush(existing);
                    } else {
                        throw new BusinessException(
                                "A pending invitation already exists for this email",
                                HttpStatus.CONFLICT,
                                "DUPLICATE_PENDING_INVITATION");
                    }
                });

        String rawToken = TokenHashUtils.generateOpaqueToken();
        Workspace workspace = actor.getWorkspace();

        WorkspaceInvitation invitation = WorkspaceInvitation.builder()
                .workspace(workspace)
                .email(normalizedEmail)
                .role(invitedRole)
                .tokenHash(TokenHashUtils.sha256Hex(rawToken))
                .status(InvitationStatus.PENDING)
                .invitedBy(actor.getUser())
                .expiresAt(now.plus(INVITATION_EXPIRATION_DAYS, ChronoUnit.DAYS))
                .build();

        WorkspaceInvitation saved = invitationRepository.save(invitation);

        emailService.sendWorkspaceInvitationEmail(
                normalizedEmail,
                workspace.getName(),
                actor.getUser().getFullName(),
                invitedRole.name(),
                rawToken,
                INVITATION_EXPIRATION_DAYS);

        auditService.record(
                workspace,
                actor.getUser(),
                "MEMBER_INVITED",
                "INVITATION",
                saved.getId(),
                "Invited " + normalizedEmail + " as " + invitedRole);
        if (collaborationNotifier != null) {
            collaborationNotifier.onMemberInvited(
                    workspace, actor.getUser(), normalizedEmail, invitedRole, saved.getId());
        }

        return toResponse(saved);
    }

    @Transactional
    public List<WorkspaceInvitationResponse> listWorkspaceInvitations(
            UUID workspaceId, UUID actorUserId) {
        authorizationService.requirePermission(
                workspaceId, actorUserId, WorkspacePermission.MEMBER_INVITE);

        Instant now = Instant.now();
        List<WorkspaceInvitation> pending = invitationRepository
                .findAllByWorkspaceIdAndStatusWithInviter(workspaceId, InvitationStatus.PENDING);

        for (WorkspaceInvitation invitation : pending) {
            if (invitation.isExpired(now)) {
                invitation.setStatus(InvitationStatus.EXPIRED);
                invitationRepository.save(invitation);
            }
        }

        return pending.stream()
                .filter(inv -> inv.getStatus() == InvitationStatus.PENDING)
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<WorkspaceInvitationResponse> listMyPendingInvitations(UUID userId) {
        User user = userRepository.findById(userId)
                .filter(User::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found"));

        return invitationRepository.findPendingForEmail(user.getEmail(), Instant.now()).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public InvitationPreviewResponse previewInvitation(String rawToken, UUID userId) {
        User user = userRepository.findById(userId)
                .filter(User::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found"));

        WorkspaceInvitation invitation = findByRawToken(rawToken);
        refreshExpirationState(invitation);

        return InvitationPreviewResponse.builder()
                .id(invitation.getId())
                .workspaceId(invitation.getWorkspace().getId())
                .workspaceName(invitation.getWorkspace().getName())
                .email(invitation.getEmail())
                .role(invitation.getRole())
                .status(invitation.getStatus())
                .invitedByName(invitation.getInvitedBy().getFullName())
                .expiresAt(invitation.getExpiresAt())
                .emailMatchesCurrentUser(invitation.getEmail().equalsIgnoreCase(user.getEmail()))
                .build();
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public WorkspaceResponse acceptInvitationByToken(String rawToken, UUID userId) {
        WorkspaceInvitation invitation = findByRawToken(rawToken);
        return acceptInvitationInternal(invitation, userId);
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public WorkspaceResponse acceptInvitationById(UUID invitationId, UUID userId) {
        WorkspaceInvitation invitation = invitationRepository.findByIdWithDetails(invitationId)
                .orElseThrow(() -> new ResourceNotFoundException("Invitation not found"));
        return acceptInvitationInternal(invitation, userId);
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public void declineInvitationByToken(String rawToken, UUID userId) {
        WorkspaceInvitation invitation = findByRawToken(rawToken);
        declineInvitationInternal(invitation, userId);
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public void declineInvitationById(UUID invitationId, UUID userId) {
        WorkspaceInvitation invitation = invitationRepository.findByIdWithDetails(invitationId)
                .orElseThrow(() -> new ResourceNotFoundException("Invitation not found"));
        declineInvitationInternal(invitation, userId);
    }

    @Transactional
    public WorkspaceInvitationResponse resendInvitation(
            UUID workspaceId, UUID actorUserId, UUID invitationId) {
        WorkspaceMember actor = authorizationService.requirePermission(
                workspaceId, actorUserId, WorkspacePermission.MEMBER_INVITE);

        WorkspaceInvitation invitation = invitationRepository
                .findByIdAndWorkspaceId(invitationId, workspaceId)
                .orElseThrow(() -> new ResourceNotFoundException("Invitation not found"));

        if (invitation.getStatus() != InvitationStatus.PENDING
                && invitation.getStatus() != InvitationStatus.EXPIRED) {
            throw new BusinessException(
                    "Only pending or expired invitations can be resent",
                    HttpStatus.BAD_REQUEST,
                    "INVITATION_NOT_RESENDABLE");
        }

        String rawToken = TokenHashUtils.generateOpaqueToken();
        invitation.setTokenHash(TokenHashUtils.sha256Hex(rawToken));
        invitation.setStatus(InvitationStatus.PENDING);
        invitation.setExpiresAt(Instant.now().plus(INVITATION_EXPIRATION_DAYS, ChronoUnit.DAYS));
        WorkspaceInvitation saved = invitationRepository.save(invitation);

        emailService.sendWorkspaceInvitationEmail(
                saved.getEmail(),
                saved.getWorkspace().getName(),
                actor.getUser().getFullName(),
                saved.getRole().name(),
                rawToken,
                INVITATION_EXPIRATION_DAYS);

        auditService.record(
                saved.getWorkspace(),
                actor.getUser(),
                "INVITATION_RESENT",
                "INVITATION",
                saved.getId(),
                "Resent invitation to " + saved.getEmail());

        return toResponse(saved);
    }

    @Transactional
    public void revokeInvitation(UUID workspaceId, UUID actorUserId, UUID invitationId) {
        WorkspaceMember actor = authorizationService.requirePermission(
                workspaceId, actorUserId, WorkspacePermission.MEMBER_INVITE);

        WorkspaceInvitation invitation = invitationRepository
                .findByIdAndWorkspaceId(invitationId, workspaceId)
                .orElseThrow(() -> new ResourceNotFoundException("Invitation not found"));

        if (invitation.getStatus() != InvitationStatus.PENDING) {
            throw new BusinessException(
                    "Only pending invitations can be revoked",
                    HttpStatus.BAD_REQUEST,
                    "INVITATION_NOT_PENDING");
        }

        invitation.setStatus(InvitationStatus.REVOKED);
        invitation.setRespondedAt(Instant.now());
        invitationRepository.save(invitation);

        auditService.record(
                invitation.getWorkspace(),
                actor.getUser(),
                "INVITATION_REVOKED",
                "INVITATION",
                invitation.getId(),
                "Revoked invitation for " + invitation.getEmail());
    }

    private WorkspaceResponse acceptInvitationInternal(WorkspaceInvitation invitation, UUID userId) {
        User user = userRepository.findById(userId)
                .filter(User::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found"));

        verifyTargetAccountAuthorized(invitation, user);
        ensurePendingAndUnexpired(invitation);

        Workspace workspace = invitation.getWorkspace();
        if (memberRepository.existsByWorkspaceIdAndUserId(workspace.getId(), user.getId())) {
            throw new BusinessException(
                    "You are already a member of this workspace",
                    HttpStatus.CONFLICT,
                    "ALREADY_WORKSPACE_MEMBER");
        }

        WorkspaceMember membership = WorkspaceMember.builder()
                .workspace(workspace)
                .user(user)
                .role(invitation.getRole())
                .build();
        memberRepository.save(membership);

        invitation.setStatus(InvitationStatus.ACCEPTED);
        invitation.setRespondedAt(Instant.now());
        invitationRepository.save(invitation);

        auditService.record(
                workspace,
                user,
                "INVITATION_ACCEPTED",
                "USER",
                user.getId(),
                user.getEmail() + " accepted invitation as " + invitation.getRole());
        if (collaborationNotifier != null) {
            collaborationNotifier.onMemberJoined(workspace, user, invitation.getRole());
        }

        long memberCount = memberRepository.countByWorkspaceId(workspace.getId());
        return WorkspaceResponse.builder()
                .id(workspace.getId())
                .name(workspace.getName())
                .slug(workspace.getSlug())
                .description(workspace.getDescription())
                .ownerId(workspace.getOwner().getId())
                .ownerName(workspace.getOwner().getFullName())
                .currentUserRole(invitation.getRole())
                .defaultMemberRole(workspace.getDefaultMemberRole())
                .allowMemberInvites(workspace.isAllowMemberInvites())
                .memberCount(memberCount)
                .version(workspace.getVersion())
                .createdAt(workspace.getCreatedAt())
                .updatedAt(workspace.getUpdatedAt())
                .build();
    }

    private void declineInvitationInternal(WorkspaceInvitation invitation, UUID userId) {
        User user = userRepository.findById(userId)
                .filter(User::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found"));

        verifyTargetAccountAuthorized(invitation, user);
        ensurePendingAndUnexpired(invitation);

        invitation.setStatus(InvitationStatus.DECLINED);
        invitation.setRespondedAt(Instant.now());
        invitationRepository.save(invitation);

        auditService.record(
                invitation.getWorkspace(),
                user,
                "INVITATION_DECLINED",
                "INVITATION",
                invitation.getId(),
                user.getEmail() + " declined invitation");
    }

    private void verifyTargetAccountAuthorized(WorkspaceInvitation invitation, User user) {
        if (!invitation.getEmail().equalsIgnoreCase(user.getEmail())) {
            throw new AccessDeniedException(
                    "This invitation was issued to a different email address");
        }
    }

    private void ensurePendingAndUnexpired(WorkspaceInvitation invitation) {
        refreshExpirationState(invitation);
        if (invitation.getStatus() == InvitationStatus.EXPIRED) {
            throw new BusinessException(
                    "This invitation has expired",
                    HttpStatus.BAD_REQUEST,
                    "INVITATION_EXPIRED");
        }
        if (invitation.getStatus() != InvitationStatus.PENDING) {
            throw new BusinessException(
                    "This invitation is no longer active (" + invitation.getStatus() + ")",
                    HttpStatus.BAD_REQUEST,
                    "INVITATION_NOT_ACTIVE");
        }
    }

    private void refreshExpirationState(WorkspaceInvitation invitation) {
        if (invitation.getStatus() == InvitationStatus.PENDING
                && invitation.isExpired(Instant.now())) {
            invitation.setStatus(InvitationStatus.EXPIRED);
            invitationRepository.save(invitation);
        }
    }

    private WorkspaceInvitation findByRawToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new ResourceNotFoundException("Invitation not found");
        }
        String tokenHash = TokenHashUtils.sha256Hex(rawToken.trim());
        return invitationRepository.findByTokenHashWithDetails(tokenHash)
                .orElseThrow(() -> new ResourceNotFoundException("Invitation not found"));
    }

    private WorkspaceInvitationResponse toResponse(WorkspaceInvitation inv) {
        return WorkspaceInvitationResponse.builder()
                .id(inv.getId())
                .workspaceId(inv.getWorkspace().getId())
                .workspaceName(inv.getWorkspace().getName())
                .email(inv.getEmail())
                .role(inv.getRole())
                .status(inv.getStatus())
                .invitedByName(inv.getInvitedBy().getFullName())
                .invitedByEmail(inv.getInvitedBy().getEmail())
                .expiresAt(inv.getExpiresAt())
                .createdAt(inv.getCreatedAt())
                .build();
    }
}
