package com.teamflow.workspace;

import com.teamflow.common.exception.BusinessException;
import com.teamflow.common.exception.ResourceNotFoundException;
import com.teamflow.project.ProjectMemberRepository;
import com.teamflow.project.ProjectRepository;
import com.teamflow.task.TaskRepository;
import com.teamflow.user.User;
import com.teamflow.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkspaceServiceTest {

    @Mock
    private WorkspaceRepository workspaceRepository;
    @Mock
    private WorkspaceMemberRepository memberRepository;
    @Mock
    private WorkspaceInvitationRepository invitationRepository;
    @Mock
    private WorkspaceAuditLogRepository auditLogRepository;
    @Mock
    private ProjectRepository projectRepository;
    @Mock
    private ProjectMemberRepository projectMemberRepository;
    @Mock
    private TaskRepository taskRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private WorkspaceAuditService auditService;

    private WorkspaceAuthorizationService authorizationService;
    private WorkspaceService workspaceService;

    @BeforeEach
    void setUp() {
        authorizationService = new WorkspaceAuthorizationService(workspaceRepository, memberRepository);
        workspaceService = new WorkspaceService(
                workspaceRepository,
                memberRepository,
                invitationRepository,
                auditLogRepository,
                projectRepository,
                projectMemberRepository,
                taskRepository,
                userRepository,
                authorizationService,
                auditService);
    }

    @Test
    void createWorkspacePersistsWorkspaceOwnerMembershipAndAuditLog() {
        User owner = buildUser("owner@teamflow.dev", "Owner One");
        CreateWorkspaceRequest req = new CreateWorkspaceRequest();
        req.setName("Acme Engineering");
        req.setDescription("Core product team");

        when(userRepository.findById(owner.getId())).thenReturn(Optional.of(owner));
        when(workspaceRepository.existsBySlug("acme-engineering")).thenReturn(false);
        when(workspaceRepository.save(any(Workspace.class))).thenAnswer(inv -> {
            Workspace ws = inv.getArgument(0);
            ws.setId(UUID.randomUUID());
            return ws;
        });

        WorkspaceResponse response = workspaceService.createWorkspace(owner.getId(), req);

        assertThat(response.getName()).isEqualTo("Acme Engineering");
        assertThat(response.getSlug()).isEqualTo("acme-engineering");
        assertThat(response.getCurrentUserRole()).isEqualTo(WorkspaceRole.OWNER);
        assertThat(response.getMemberCount()).isEqualTo(1L);
        verify(memberRepository).save(any(WorkspaceMember.class));
        verify(auditService).record(any(), eq(owner), eq("WORKSPACE_CREATED"), eq("WORKSPACE"), any(), any());
    }

    @Test
    void viewerCannotUpdateWorkspaceAndAdminCannotDeleteWorkspace() {
        User viewerUser = buildUser("viewer@teamflow.dev", "Viewer");
        User adminUser = buildUser("admin@teamflow.dev", "Admin");
        Workspace ws = buildWorkspace("Alpha", viewerUser);

        WorkspaceMember viewerMember = WorkspaceMember.builder()
                .id(UUID.randomUUID()).workspace(ws).user(viewerUser).role(WorkspaceRole.VIEWER).build();
        WorkspaceMember adminMember = WorkspaceMember.builder()
                .id(UUID.randomUUID()).workspace(ws).user(adminUser).role(WorkspaceRole.ADMIN).build();

        when(workspaceRepository.existsById(ws.getId())).thenReturn(true);
        when(memberRepository.findByWorkspaceIdAndUserId(ws.getId(), viewerUser.getId()))
                .thenReturn(Optional.of(viewerMember));
        when(memberRepository.findByWorkspaceIdAndUserId(ws.getId(), adminUser.getId()))
                .thenReturn(Optional.of(adminMember));

        UpdateWorkspaceRequest updateReq = new UpdateWorkspaceRequest();
        updateReq.setName("Alpha Updated");
        updateReq.setDefaultMemberRole(WorkspaceRole.MEMBER);

        assertThatThrownBy(() -> workspaceService.updateWorkspace(ws.getId(), viewerUser.getId(), updateReq))
                .isInstanceOf(AccessDeniedException.class);

        assertThatThrownBy(() -> workspaceService.deleteWorkspace(ws.getId(), adminUser.getId()))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void crossTenantAccessAndCrossWorkspaceMemberIdsAreRejected() {
        User outsider = buildUser("outsider@teamflow.dev", "Outsider");
        User owner = buildUser("owner@teamflow.dev", "Owner");
        Workspace wsA = buildWorkspace("Workspace A", owner);
        WorkspaceMember ownerMember = WorkspaceMember.builder()
                .id(UUID.randomUUID()).workspace(wsA).user(owner).role(WorkspaceRole.OWNER).build();

        when(workspaceRepository.existsById(wsA.getId())).thenReturn(true);
        when(memberRepository.findByWorkspaceIdAndUserId(wsA.getId(), outsider.getId()))
                .thenReturn(Optional.empty());
        when(memberRepository.findByWorkspaceIdAndUserId(wsA.getId(), owner.getId()))
                .thenReturn(Optional.of(ownerMember));

        // Non-member denied access to workspace A
        assertThatThrownBy(() -> workspaceService.getWorkspace(wsA.getId(), outsider.getId()))
                .isInstanceOf(AccessDeniedException.class);

        // Member ID from another workspace yields 404 when queried inside workspace A
        UUID otherWorkspaceMemberId = UUID.randomUUID();
        when(memberRepository.findByIdAndWorkspaceId(otherWorkspaceMemberId, wsA.getId()))
                .thenReturn(Optional.empty());

        UpdateMemberRoleRequest roleReq = new UpdateMemberRoleRequest();
        roleReq.setRole(WorkspaceRole.VIEWER);

        assertThatThrownBy(() -> workspaceService.updateMemberRole(
                wsA.getId(), owner.getId(), otherWorkspaceMemberId, roleReq))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void preventsSelfRoleModificationAndAdminPrivilegeEscalation() {
        User adminUser = buildUser("admin@teamflow.dev", "Admin");
        User targetUser = buildUser("member@teamflow.dev", "Member");
        Workspace ws = buildWorkspace("Alpha", adminUser);

        WorkspaceMember adminMember = WorkspaceMember.builder()
                .id(UUID.randomUUID()).workspace(ws).user(adminUser).role(WorkspaceRole.ADMIN).build();
        WorkspaceMember targetMember = WorkspaceMember.builder()
                .id(UUID.randomUUID()).workspace(ws).user(targetUser).role(WorkspaceRole.MEMBER).build();

        when(workspaceRepository.existsById(ws.getId())).thenReturn(true);
        when(memberRepository.findByWorkspaceIdAndUserId(ws.getId(), adminUser.getId()))
                .thenReturn(Optional.of(adminMember));
        when(memberRepository.findByIdAndWorkspaceId(adminMember.getId(), ws.getId()))
                .thenReturn(Optional.of(adminMember));
        when(memberRepository.findByIdAndWorkspaceId(targetMember.getId(), ws.getId()))
                .thenReturn(Optional.of(targetMember));

        UpdateMemberRoleRequest selfReq = new UpdateMemberRoleRequest();
        selfReq.setRole(WorkspaceRole.MEMBER);
        assertThatThrownBy(() -> workspaceService.updateMemberRole(
                ws.getId(), adminUser.getId(), adminMember.getId(), selfReq))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo("CANNOT_MODIFY_OWN_ROLE");

        UpdateMemberRoleRequest escalateReq = new UpdateMemberRoleRequest();
        escalateReq.setRole(WorkspaceRole.ADMIN);
        assertThatThrownBy(() -> workspaceService.updateMemberRole(
                ws.getId(), adminUser.getId(), targetMember.getId(), escalateReq))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void finalOwnerCannotLeaveAndOwnershipTransferIsAtomic() {
        User ownerUser = buildUser("owner@teamflow.dev", "Owner");
        User memberUser = buildUser("member@teamflow.dev", "New Owner");
        Workspace ws = buildWorkspace("Alpha", ownerUser);

        WorkspaceMember ownerMember = WorkspaceMember.builder()
                .id(UUID.randomUUID()).workspace(ws).user(ownerUser).role(WorkspaceRole.OWNER).build();
        WorkspaceMember targetMember = WorkspaceMember.builder()
                .id(UUID.randomUUID()).workspace(ws).user(memberUser).role(WorkspaceRole.MEMBER).build();

        when(workspaceRepository.existsById(ws.getId())).thenReturn(true);
        when(memberRepository.findByWorkspaceIdAndUserId(ws.getId(), ownerUser.getId()))
                .thenReturn(Optional.of(ownerMember));
        when(memberRepository.countByWorkspaceIdAndRole(ws.getId(), WorkspaceRole.OWNER)).thenReturn(1L);

        assertThatThrownBy(() -> workspaceService.leaveWorkspace(ws.getId(), ownerUser.getId()))
                .isInstanceOf(BusinessException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.CONFLICT);

        when(memberRepository.findByIdAndWorkspaceId(targetMember.getId(), ws.getId()))
                .thenReturn(Optional.of(targetMember));
        when(workspaceRepository.save(any(Workspace.class))).thenAnswer(inv -> inv.getArgument(0));
        when(memberRepository.countByWorkspaceId(ws.getId())).thenReturn(2L);

        TransferOwnershipRequest transferReq = new TransferOwnershipRequest();
        transferReq.setTargetMemberId(targetMember.getId());

        WorkspaceResponse transferred =
                workspaceService.transferOwnership(ws.getId(), ownerUser.getId(), transferReq);

        assertThat(targetMember.getRole()).isEqualTo(WorkspaceRole.OWNER);
        assertThat(ownerMember.getRole()).isEqualTo(WorkspaceRole.ADMIN);
        assertThat(ws.getOwner()).isEqualTo(memberUser);
        assertThat(transferred.getOwnerId()).isEqualTo(memberUser.getId());
        assertThat(transferred.getCurrentUserRole()).isEqualTo(WorkspaceRole.ADMIN);
    }

    @Test
    void listsMultipleWorkspacesForUser() {
        User user = buildUser("multi@teamflow.dev", "Multi User");
        Workspace ws1 = buildWorkspace("Design", user);
        Workspace ws2 = buildWorkspace("Engineering", user);

        WorkspaceMember m1 = WorkspaceMember.builder()
                .id(UUID.randomUUID()).workspace(ws1).user(user).role(WorkspaceRole.OWNER).build();
        WorkspaceMember m2 = WorkspaceMember.builder()
                .id(UUID.randomUUID()).workspace(ws2).user(user).role(WorkspaceRole.VIEWER).build();

        when(memberRepository.findAllByUserIdWithWorkspace(user.getId())).thenReturn(List.of(m1, m2));
        when(memberRepository.countByWorkspaceId(ws1.getId())).thenReturn(3L);
        when(memberRepository.countByWorkspaceId(ws2.getId())).thenReturn(8L);

        List<WorkspaceResponse> results = workspaceService.listUserWorkspaces(user.getId());

        assertThat(results).hasSize(2);
        assertThat(results.get(0).getCurrentUserRole()).isEqualTo(WorkspaceRole.OWNER);
        assertThat(results.get(1).getCurrentUserRole()).isEqualTo(WorkspaceRole.VIEWER);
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
                .slug(name.toLowerCase().replace(' ', '-'))
                .owner(owner)
                .defaultMemberRole(WorkspaceRole.MEMBER)
                .build();
        ws.setId(UUID.randomUUID());
        return ws;
    }
}
