package com.teamflow.workspace;

import com.teamflow.common.dto.PageResponse;
import com.teamflow.common.exception.ResourceNotFoundException;
import com.teamflow.user.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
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
class WorkspaceAuthorizationAndAuditFullTest {

    @Mock private WorkspaceRepository workspaceRepository;
    @Mock private WorkspaceMemberRepository workspaceMemberRepository;
    @Mock private WorkspaceAuditLogRepository auditLogRepository;

    @Test
    void enforcesAllFourRolesAndMemberInviteToggleWithTenantIsolation() {
        WorkspaceAuthorizationService authz =
                new WorkspaceAuthorizationService(workspaceRepository, workspaceMemberRepository);

        UUID wsId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        Workspace ws = Workspace.builder().name("Acme").slug("acme").allowMemberInvites(false).build();
        ReflectionTestUtils.setField(ws, "id", wsId);
        User user = User.builder().email("u@teamflow.local").fullName("User").passwordHash("h").build();
        ReflectionTestUtils.setField(user, "id", userId);

        when(workspaceRepository.existsById(wsId)).thenReturn(true);

        // Non-member is denied
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(wsId, userId)).thenReturn(Optional.empty());
        assertThat(authz.hasPermission(null, userId, WorkspacePermission.WORKSPACE_READ)).isFalse();
        assertThat(authz.hasPermission(wsId, userId, WorkspacePermission.WORKSPACE_READ)).isFalse();
        assertThatThrownBy(() -> authz.requireMembership(wsId, userId))
                .isInstanceOf(AccessDeniedException.class);

        // VIEWER: read only
        WorkspaceMember viewer = WorkspaceMember.builder().workspace(ws).user(user).role(WorkspaceRole.VIEWER).build();
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(wsId, userId)).thenReturn(Optional.of(viewer));
        assertThat(authz.hasPermission(wsId, userId, WorkspacePermission.WORKSPACE_READ)).isTrue();
        assertThat(authz.hasPermission(wsId, userId, WorkspacePermission.TASK_WRITE)).isFalse();
        assertThat(authz.hasPermission(wsId, userId, WorkspacePermission.PROJECT_MANAGE)).isFalse();
        assertThat(authz.hasPermission(wsId, userId, WorkspacePermission.WORKSPACE_DELETE)).isFalse();
        assertThatThrownBy(() -> authz.requirePermission(wsId, userId, WorkspacePermission.TASK_WRITE))
                .isInstanceOf(AccessDeniedException.class);

        // MEMBER: task/comment write, project/admin/owner denied; invite governed by workspace flag
        WorkspaceMember member = WorkspaceMember.builder().workspace(ws).user(user).role(WorkspaceRole.MEMBER).build();
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(wsId, userId)).thenReturn(Optional.of(member));
        assertThat(authz.hasPermission(wsId, userId, WorkspacePermission.TASK_WRITE)).isTrue();
        assertThat(authz.hasPermission(wsId, userId, WorkspacePermission.COMMENT_WRITE)).isTrue();
        assertThat(authz.hasPermission(wsId, userId, WorkspacePermission.MEMBER_INVITE)).isFalse();
        ws.setAllowMemberInvites(true);
        assertThat(authz.hasPermission(wsId, userId, WorkspacePermission.MEMBER_INVITE)).isTrue();
        assertThat(authz.hasPermission(wsId, userId, WorkspacePermission.PROJECT_MANAGE)).isFalse();

        // ADMIN: project, settings, invite, role change, moderation; cannot delete or transfer ownership
        WorkspaceMember admin = WorkspaceMember.builder().workspace(ws).user(user).role(WorkspaceRole.ADMIN).build();
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(wsId, userId)).thenReturn(Optional.of(admin));
        assertThat(authz.hasPermission(wsId, userId, WorkspacePermission.PROJECT_MANAGE)).isTrue();
        assertThat(authz.hasPermission(wsId, userId, WorkspacePermission.COMMENT_MODERATE)).isTrue();
        assertThat(authz.hasPermission(wsId, userId, WorkspacePermission.WORKSPACE_UPDATE)).isTrue();
        assertThat(authz.hasPermission(wsId, userId, WorkspacePermission.WORKSPACE_DELETE)).isFalse();
        assertThat(authz.hasPermission(wsId, userId, WorkspacePermission.WORKSPACE_TRANSFER_OWNERSHIP)).isFalse();

        // OWNER: full permission set
        WorkspaceMember owner = WorkspaceMember.builder().workspace(ws).user(user).role(WorkspaceRole.OWNER).build();
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(wsId, userId)).thenReturn(Optional.of(owner));
        for (WorkspacePermission perm : WorkspacePermission.values()) {
            assertThat(authz.hasPermission(wsId, userId, perm)).isTrue();
        }

        // Non-existent workspace returns 404
        UUID missingWsId = UUID.randomUUID();
        when(workspaceRepository.existsById(missingWsId)).thenReturn(false);
        assertThatThrownBy(() -> authz.requireMembership(missingWsId, userId))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void workspaceAuditServiceRecordsAndServesAuthorizedLogs() {
        WorkspaceAuthorizationService authz =
                new WorkspaceAuthorizationService(workspaceRepository, workspaceMemberRepository);
        WorkspaceAuditService auditService = new WorkspaceAuditService(auditLogRepository, authz);

        UUID wsId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        Workspace ws = Workspace.builder().name("Acme").slug("acme").build();
        ReflectionTestUtils.setField(ws, "id", wsId);
        User actor = User.builder().email("owner@teamflow.local").fullName("Owner").passwordHash("h").build();
        ReflectionTestUtils.setField(actor, "id", actorId);

        auditService.record(ws, actor, "OWNERSHIP_TRANSFERRED", "WORKSPACE", wsId, "Transferred ownership");
        ArgumentCaptor<WorkspaceAuditLog> captor = ArgumentCaptor.forClass(WorkspaceAuditLog.class);
        verify(auditLogRepository).save(captor.capture());
        assertThat(captor.getValue().getAction()).isEqualTo("OWNERSHIP_TRANSFERRED");

        WorkspaceAuditLog logRow = captor.getValue();
        ReflectionTestUtils.setField(logRow, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(logRow, "createdAt", Instant.now());

        when(workspaceRepository.existsById(wsId)).thenReturn(true);
        WorkspaceMember admin = WorkspaceMember.builder().workspace(ws).user(actor).role(WorkspaceRole.ADMIN).build();
        when(workspaceMemberRepository.findByWorkspaceIdAndUserId(wsId, actorId)).thenReturn(Optional.of(admin));
        when(auditLogRepository.findRecentByWorkspaceId(wsId)).thenReturn(List.of(logRow));

        List<WorkspaceAuditLogResponse> logs = auditService.listRecentLogs(wsId, actorId);
        assertThat(logs).hasSize(1);
        assertThat(logs.get(0).getAction()).isEqualTo("OWNERSHIP_TRANSFERRED");
    }
}
