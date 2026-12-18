package com.teamflow.workspace;

import com.teamflow.auth.EmailService;
import com.teamflow.common.exception.BusinessException;
import com.teamflow.common.util.TokenHashUtils;
import com.teamflow.user.User;
import com.teamflow.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkspaceInvitationServiceTest {

    @Mock
    private WorkspaceRepository workspaceRepository;
    @Mock
    private WorkspaceInvitationRepository invitationRepository;
    @Mock
    private WorkspaceMemberRepository memberRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private WorkspaceAuditService auditService;
    @Mock
    private EmailService emailService;

    private WorkspaceInvitationService invitationService;

    @BeforeEach
    void setUp() {
        WorkspaceAuthorizationService authService =
                new WorkspaceAuthorizationService(workspaceRepository, memberRepository);
        invitationService = new WorkspaceInvitationService(
                invitationRepository,
                memberRepository,
                userRepository,
                authService,
                auditService,
                emailService);
    }

    @Test
    void inviteMemberHashesTokenPreventsDuplicateAndDispatchesEmail() {
        User owner = buildUser("owner@teamflow.dev", "Owner");
        Workspace ws = buildWorkspace("Product", owner);
        WorkspaceMember ownerMember = WorkspaceMember.builder()
                .id(UUID.randomUUID()).workspace(ws).user(owner).role(WorkspaceRole.OWNER).build();

        when(workspaceRepository.existsById(ws.getId())).thenReturn(true);
        when(memberRepository.findByWorkspaceIdAndUserId(ws.getId(), owner.getId()))
                .thenReturn(Optional.of(ownerMember));
        when(memberRepository.existsByWorkspaceIdAndUserEmailIgnoreCase(ws.getId(), "new@teamflow.dev"))
                .thenReturn(false);
        when(invitationRepository.findByWorkspaceIdAndEmailIgnoreCaseAndStatus(
                ws.getId(), "new@teamflow.dev", InvitationStatus.PENDING))
                .thenReturn(Optional.empty());
        when(invitationRepository.save(any(WorkspaceInvitation.class))).thenAnswer(inv -> {
            WorkspaceInvitation saved = inv.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });

        InviteMemberRequest req = new InviteMemberRequest();
        req.setEmail("  NEW@TeamFlow.dev ");
        req.setRole(WorkspaceRole.MEMBER);

        WorkspaceInvitationResponse response = invitationService.inviteMember(ws.getId(), owner.getId(), req);

        ArgumentCaptor<String> rawTokenCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendWorkspaceInvitationEmail(
                eq("new@teamflow.dev"), eq("Product"), eq("Owner"), eq("MEMBER"), rawTokenCaptor.capture(), eq(7L));
        String rawToken = rawTokenCaptor.getValue();

        ArgumentCaptor<WorkspaceInvitation> invCaptor = ArgumentCaptor.forClass(WorkspaceInvitation.class);
        verify(invitationRepository).save(invCaptor.capture());
        assertThat(invCaptor.getValue().getTokenHash()).isEqualTo(TokenHashUtils.sha256Hex(rawToken));
        assertThat(invCaptor.getValue().getTokenHash()).isNotEqualTo(rawToken);
        assertThat(response.getEmail()).isEqualTo("new@teamflow.dev");
    }

    @Test
    void acceptInvitationRequiresMatchingEmailAndRejectsExpiredOrRevoked() {
        User owner = buildUser("owner@teamflow.dev", "Owner");
        User invitedUser = buildUser("invitee@teamflow.dev", "Invitee");
        User wrongUser = buildUser("attacker@teamflow.dev", "Attacker");
        Workspace ws = buildWorkspace("Product", owner);

        String rawToken = "secure-invite-token";
        WorkspaceInvitation pending = WorkspaceInvitation.builder()
                .workspace(ws)
                .email("invitee@teamflow.dev")
                .role(WorkspaceRole.MEMBER)
                .tokenHash(TokenHashUtils.sha256Hex(rawToken))
                .status(InvitationStatus.PENDING)
                .invitedBy(owner)
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();
        pending.setId(UUID.randomUUID());

        when(invitationRepository.findByTokenHashWithDetails(pending.getTokenHash()))
                .thenReturn(Optional.of(pending));
        when(userRepository.findById(wrongUser.getId())).thenReturn(Optional.of(wrongUser));
        when(userRepository.findById(invitedUser.getId())).thenReturn(Optional.of(invitedUser));

        // Wrong user email rejected
        assertThatThrownBy(() -> invitationService.acceptInvitationByToken(rawToken, wrongUser.getId()))
                .isInstanceOf(AccessDeniedException.class);

        // Authorized user accepts
        when(memberRepository.existsByWorkspaceIdAndUserId(ws.getId(), invitedUser.getId())).thenReturn(false);
        when(memberRepository.countByWorkspaceId(ws.getId())).thenReturn(2L);

        WorkspaceResponse accepted = invitationService.acceptInvitationByToken(rawToken, invitedUser.getId());
        assertThat(accepted.getCurrentUserRole()).isEqualTo(WorkspaceRole.MEMBER);
        assertThat(pending.getStatus()).isEqualTo(InvitationStatus.ACCEPTED);

        // Expired invitation rejected
        pending.setStatus(InvitationStatus.PENDING);
        pending.setExpiresAt(Instant.now().minusSeconds(60));
        assertThatThrownBy(() -> invitationService.acceptInvitationByToken(rawToken, invitedUser.getId()))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo("INVITATION_EXPIRED");

        // Revoked invitation rejected
        pending.setStatus(InvitationStatus.REVOKED);
        pending.setExpiresAt(Instant.now().plusSeconds(3600));
        assertThatThrownBy(() -> invitationService.acceptInvitationByToken(rawToken, invitedUser.getId()))
                .isInstanceOf(BusinessException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    private User buildUser(String email, String name) {
        User user = User.builder()
                .email(email)
                .passwordHash("hash")
                .fullName(name)
                .active(true)
                .build();
        user.setId(UUID.randomUUID());
        return user;
    }

    private Workspace buildWorkspace(String name, User owner) {
        Workspace ws = Workspace.builder()
                .name(name)
                .slug("product")
                .owner(owner)
                .build();
        ws.setId(UUID.randomUUID());
        return ws;
    }
}
