package com.teamflow.workspace;

import com.teamflow.auth.EmailService;
import com.teamflow.common.exception.BusinessException;
import com.teamflow.common.util.TokenHashUtils;
import com.teamflow.notification.CollaborationNotifier;
import com.teamflow.project.ProjectMemberRepository;
import com.teamflow.project.ProjectRepository;
import com.teamflow.task.TaskRepository;
import com.teamflow.user.User;
import com.teamflow.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkspaceAndInvitationFullTest {

    @Mock private WorkspaceRepository workspaceRepository;
    @Mock private WorkspaceMemberRepository memberRepository;
    @Mock private WorkspaceInvitationRepository invitationRepository;
    @Mock private WorkspaceAuditLogRepository auditLogRepository;
    @Mock private ProjectRepository projectRepository;
    @Mock private ProjectMemberRepository projectMemberRepository;
    @Mock private TaskRepository taskRepository;
    @Mock private UserRepository userRepository;
    @Mock private WorkspaceAuthorizationService authorizationService;
    @Mock private WorkspaceAuditService auditService;
    @Mock private CollaborationNotifier collaborationNotifier;
    @Mock private EmailService emailService;

    @Test
    void workspaceServiceCoversUpdateLeaveDeleteRoleChangeAndOwnershipTransfer() {
        WorkspaceService service = new WorkspaceService(
                workspaceRepository, memberRepository, invitationRepository, auditLogRepository,
                projectRepository, projectMemberRepository, taskRepository, userRepository,
                authorizationService, auditService);
        ReflectionTestUtils.setField(service, "collaborationNotifier", collaborationNotifier);

        UUID wsId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID memberUserId = UUID.randomUUID();
        UUID memberRowId = UUID.randomUUID();

        User ownerUser = User.builder().email("owner@teamflow.local").fullName("Owner").passwordHash("h").active(true).build();
        ReflectionTestUtils.setField(ownerUser, "id", ownerId);
        User memberUser = User.builder().email("sam@teamflow.local").fullName("Sam").passwordHash("h").active(true).build();
        ReflectionTestUtils.setField(memberUser, "id", memberUserId);

        Workspace ws = Workspace.builder()
                .name("Acme").slug("acme").owner(ownerUser)
                .defaultMemberRole(WorkspaceRole.MEMBER).allowMemberInvites(false).build();
        ReflectionTestUtils.setField(ws, "id", wsId);

        WorkspaceMember ownerMembership = WorkspaceMember.builder().workspace(ws).user(ownerUser).role(WorkspaceRole.OWNER).build();
        ReflectionTestUtils.setField(ownerMembership, "id", UUID.randomUUID());
        WorkspaceMember samMembership = WorkspaceMember.builder().workspace(ws).user(memberUser).role(WorkspaceRole.MEMBER).build();
        ReflectionTestUtils.setField(samMembership, "id", memberRowId);

        when(authorizationService.requirePermission(wsId, ownerId, WorkspacePermission.WORKSPACE_UPDATE)).thenReturn(ownerMembership);
        when(workspaceRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(memberRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(memberRepository.countByWorkspaceId(wsId)).thenReturn(2L);

        UpdateWorkspaceRequest upReq = new UpdateWorkspaceRequest();
        upReq.setName("Acme Engineering");
        upReq.setDescription("Core SaaS");
        upReq.setDefaultMemberRole(WorkspaceRole.VIEWER);
        upReq.setAllowMemberInvites(true);
        WorkspaceResponse updated = service.updateWorkspace(wsId, ownerId, upReq);
        assertThat(updated.getName()).isEqualTo("Acme Engineering");
        assertThat(updated.isAllowMemberInvites()).isTrue();

        // Reject OWNER as default member role
        upReq.setDefaultMemberRole(WorkspaceRole.OWNER);
        assertThatThrownBy(() -> service.updateWorkspace(wsId, ownerId, upReq))
                .isInstanceOf(BusinessException.class)
                .extracting("status").isEqualTo(HttpStatus.BAD_REQUEST);

        // Final sole owner cannot leave
        when(authorizationService.requireMembership(wsId, ownerId)).thenReturn(ownerMembership);
        when(memberRepository.countByWorkspaceIdAndRole(wsId, WorkspaceRole.OWNER)).thenReturn(1L);
        assertThatThrownBy(() -> service.leaveWorkspace(wsId, ownerId))
                .isInstanceOf(BusinessException.class)
                .extracting("status").isEqualTo(HttpStatus.CONFLICT);

        // Non-owner can leave cleanly and assignments/watchers are cleared
        when(authorizationService.requireMembership(wsId, memberUserId)).thenReturn(samMembership);
        service.leaveWorkspace(wsId, memberUserId);
        verify(taskRepository).unassignAllForUserInWorkspace(wsId, memberUserId);
        verify(memberRepository).delete(samMembership);

        // Role modification invariants: cannot change own role or assign OWNER directly
        when(authorizationService.requirePermission(wsId, ownerId, WorkspacePermission.MEMBER_MANAGE_ROLES)).thenReturn(ownerMembership);
        when(memberRepository.findByIdAndWorkspaceId(ownerMembership.getId(), wsId)).thenReturn(Optional.of(ownerMembership));
        UpdateMemberRoleRequest roleReq = new UpdateMemberRoleRequest();
        roleReq.setRole(WorkspaceRole.ADMIN);
        assertThatThrownBy(() -> service.updateMemberRole(wsId, ownerId, ownerMembership.getId(), roleReq))
                .isInstanceOf(BusinessException.class)
                .extracting("status").isEqualTo(HttpStatus.BAD_REQUEST);

        when(memberRepository.findByIdAndWorkspaceId(memberRowId, wsId)).thenReturn(Optional.of(samMembership));
        roleReq.setRole(WorkspaceRole.OWNER);
        assertThatThrownBy(() -> service.updateMemberRole(wsId, ownerId, memberRowId, roleReq))
                .isInstanceOf(BusinessException.class);

        roleReq.setRole(WorkspaceRole.ADMIN);
        WorkspaceMemberResponse promoted = service.updateMemberRole(wsId, ownerId, memberRowId, roleReq);
        assertThat(promoted.getRole()).isEqualTo(WorkspaceRole.ADMIN);

        // Ownership transfer transfers workspace.owner & swaps roles
        when(authorizationService.requirePermission(wsId, ownerId, WorkspacePermission.WORKSPACE_TRANSFER_OWNERSHIP)).thenReturn(ownerMembership);
        when(memberRepository.findByIdAndWorkspaceId(memberRowId, wsId)).thenReturn(Optional.of(samMembership));
        TransferOwnershipRequest xferReq = new TransferOwnershipRequest();
        xferReq.setTargetMemberId(memberRowId);
        WorkspaceResponse afterXfer = service.transferOwnership(wsId, ownerId, xferReq);
        assertThat(afterXfer.getOwnerId()).isEqualTo(memberUserId);
        assertThat(afterXfer.getCurrentUserRole()).isEqualTo(WorkspaceRole.ADMIN);
        assertThat(ownerMembership.getRole()).isEqualTo(WorkspaceRole.ADMIN);
        assertThat(samMembership.getRole()).isEqualTo(WorkspaceRole.OWNER);

        // Delete workspace cleans all tenant artifacts
        service.deleteWorkspace(wsId, ownerId);
        verify(workspaceRepository).deleteWorkspaceById(wsId);
    }

    @Test
    void invitationServiceHandlesGuardsPreviewAcceptDeclineResendAndRevoke() {
        WorkspaceInvitationService service = new WorkspaceInvitationService(
                invitationRepository, memberRepository, userRepository,
                authorizationService, auditService, emailService);
        ReflectionTestUtils.setField(service, "collaborationNotifier", collaborationNotifier);

        UUID wsId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();
        UUID targetId = UUID.randomUUID();
        UUID invId = UUID.randomUUID();

        User owner = User.builder().email("owner@teamflow.local").fullName("Owner").passwordHash("h").active(true).build();
        ReflectionTestUtils.setField(owner, "id", ownerId);
        User admin = User.builder().email("admin@teamflow.local").fullName("Admin").passwordHash("h").active(true).build();
        ReflectionTestUtils.setField(admin, "id", adminId);
        User target = User.builder().email("target@teamflow.local").fullName("Target").passwordHash("h").active(true).build();
        ReflectionTestUtils.setField(target, "id", targetId);

        Workspace ws = Workspace.builder().name("Acme").slug("acme").owner(owner).build();
        ReflectionTestUtils.setField(ws, "id", wsId);
        WorkspaceMember ownerMem = WorkspaceMember.builder().workspace(ws).user(owner).role(WorkspaceRole.OWNER).build();
        WorkspaceMember adminMem = WorkspaceMember.builder().workspace(ws).user(admin).role(WorkspaceRole.ADMIN).build();

        // Admin cannot invite another ADMIN
        when(authorizationService.requirePermission(wsId, adminId, WorkspacePermission.MEMBER_INVITE)).thenReturn(adminMem);
        InviteMemberRequest adminInvite = new InviteMemberRequest();
        adminInvite.setEmail("target@teamflow.local");
        adminInvite.setRole(WorkspaceRole.ADMIN);
        assertThatThrownBy(() -> service.inviteMember(wsId, adminId, adminInvite))
                .isInstanceOf(AccessDeniedException.class);

        // Cannot invite OWNER
        adminInvite.setRole(WorkspaceRole.OWNER);
        assertThatThrownBy(() -> service.inviteMember(wsId, adminId, adminInvite))
                .isInstanceOf(BusinessException.class);

        // Duplicate active invitation blocked
        when(authorizationService.requirePermission(wsId, ownerId, WorkspacePermission.MEMBER_INVITE)).thenReturn(ownerMem);
        InviteMemberRequest memberInvite = new InviteMemberRequest();
        memberInvite.setEmail("target@teamflow.local");
        memberInvite.setRole(WorkspaceRole.MEMBER);
        WorkspaceInvitation activeInv = WorkspaceInvitation.builder()
                .workspace(ws).email("target@teamflow.local").role(WorkspaceRole.MEMBER)
                .status(InvitationStatus.PENDING).invitedBy(owner)
                .tokenHash(TokenHashUtils.sha256Hex("raw-invite"))
                .expiresAt(Instant.now().plus(3, ChronoUnit.DAYS))
                .build();
        ReflectionTestUtils.setField(activeInv, "id", invId);
        when(invitationRepository.findByWorkspaceIdAndEmailIgnoreCaseAndStatus(wsId, "target@teamflow.local", InvitationStatus.PENDING))
                .thenReturn(Optional.of(activeInv));
        assertThatThrownBy(() -> service.inviteMember(wsId, ownerId, memberInvite))
                .isInstanceOf(BusinessException.class)
                .extracting("status").isEqualTo(HttpStatus.CONFLICT);

        // Preview + Accept by ID validates email match & creates membership
        when(userRepository.findById(targetId)).thenReturn(Optional.of(target));
        when(invitationRepository.findByTokenHashWithDetails(TokenHashUtils.sha256Hex("raw-invite")))
                .thenReturn(Optional.of(activeInv));
        InvitationPreviewResponse preview = service.previewInvitation("raw-invite", targetId);
        assertThat(preview.isEmailMatchesCurrentUser()).isTrue();

        when(invitationRepository.findByIdWithDetails(invId)).thenReturn(Optional.of(activeInv));
        when(memberRepository.countByWorkspaceId(wsId)).thenReturn(2L);
        WorkspaceResponse joined = service.acceptInvitationById(invId, targetId);
        assertThat(joined.getCurrentUserRole()).isEqualTo(WorkspaceRole.MEMBER);
        assertThat(activeInv.getStatus()).isEqualTo(InvitationStatus.ACCEPTED);

        // Wrong user email rejected when trying to decline
        WorkspaceInvitation pending2 = WorkspaceInvitation.builder()
                .workspace(ws).email("other@teamflow.local").role(WorkspaceRole.VIEWER)
                .status(InvitationStatus.PENDING).invitedBy(owner)
                .tokenHash(TokenHashUtils.sha256Hex("tok-2"))
                .expiresAt(Instant.now().plus(2, ChronoUnit.DAYS))
                .build();
        UUID inv2Id = UUID.randomUUID();
        ReflectionTestUtils.setField(pending2, "id", inv2Id);
        when(invitationRepository.findByIdWithDetails(inv2Id)).thenReturn(Optional.of(pending2));
        assertThatThrownBy(() -> service.declineInvitationById(inv2Id, targetId))
                .isInstanceOf(AccessDeniedException.class);

        // Resend & Revoke
        when(invitationRepository.findByIdAndWorkspaceId(inv2Id, wsId)).thenReturn(Optional.of(pending2));
        when(invitationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        WorkspaceInvitationResponse resent = service.resendInvitation(wsId, ownerId, inv2Id);
        assertThat(resent.getStatus()).isEqualTo(InvitationStatus.PENDING);

        service.revokeInvitation(wsId, ownerId, inv2Id);
        assertThat(pending2.getStatus()).isEqualTo(InvitationStatus.REVOKED);
    }
}
