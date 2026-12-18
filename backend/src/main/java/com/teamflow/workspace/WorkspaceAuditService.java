package com.teamflow.workspace;

import com.teamflow.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Records and queries workspace-level configuration and membership audit events.
 */
@Service
@RequiredArgsConstructor
public class WorkspaceAuditService {

    private final WorkspaceAuditLogRepository auditLogRepository;
    private final WorkspaceAuthorizationService authorizationService;

    @Transactional
    public void record(
            Workspace workspace,
            User actor,
            String action,
            String targetType,
            UUID targetId,
            String details) {
        WorkspaceAuditLog logEntry = WorkspaceAuditLog.builder()
                .workspace(workspace)
                .actor(actor)
                .action(action)
                .targetType(targetType)
                .targetId(targetId)
                .details(details)
                .build();
        auditLogRepository.save(logEntry);
    }

    @Transactional(readOnly = true)
    public List<WorkspaceAuditLogResponse> listRecentLogs(UUID workspaceId, UUID actorUserId) {
        authorizationService.requirePermission(workspaceId, actorUserId, WorkspacePermission.AUDIT_READ);
        return auditLogRepository.findRecentByWorkspaceId(workspaceId).stream()
                .limit(50)
                .map(entry -> WorkspaceAuditLogResponse.builder()
                        .id(entry.getId())
                        .action(entry.getAction())
                        .actorName(entry.getActor() != null ? entry.getActor().getFullName() : "System")
                        .actorEmail(entry.getActor() != null ? entry.getActor().getEmail() : null)
                        .targetType(entry.getTargetType())
                        .targetId(entry.getTargetId())
                        .details(entry.getDetails())
                        .createdAt(entry.getCreatedAt())
                        .build())
                .toList();
    }
}
