package com.teamflow.notification;

import com.teamflow.auth.EmailService;
import com.teamflow.common.dto.PageResponse;
import com.teamflow.common.exception.ResourceNotFoundException;
import com.teamflow.common.metrics.TeamFlowMetrics;
import com.teamflow.user.User;
import com.teamflow.workspace.Workspace;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Persists notifications inside PostgreSQL and pushes real-time STOMP user events
 * strictly after transaction commit, honoring user preferences, self-action suppression,
 * and deduplication keys.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private static final int DEFAULT_SIZE = 20;
    private static final int MAX_SIZE = 100;

    private final NotificationRepository notificationRepository;
    private final NotificationPreferenceRepository preferenceRepository;
    private final NotificationPreferenceService preferenceService;
    private final SimpMessagingTemplate messagingTemplate;
    private final EmailService emailService;

    @Autowired(required = false)
    private TeamFlowMetrics metrics;

    @Transactional
    public NotificationResponse notifyUser(
            User recipient,
            User actor,
            Workspace workspace,
            NotificationType type,
            String title,
            String message,
            String resourceType,
            UUID resourceId,
            String actionUrl,
            String dedupeKey) {
        if (recipient == null || !recipient.isActive()) {
            return null;
        }
        // Do not notify users about their own actions
        if (actor != null && actor.getId().equals(recipient.getId())) {
            return null;
        }

        NotificationPreference pref = preferenceRepository.findByUserId(recipient.getId()).orElse(null);
        boolean allowInApp = preferenceService.isTypeAllowedInApp(pref, type);
        boolean allowEmail = pref != null && pref.isEmailEnabled()
                && preferenceService.isCategoryEnabled(pref, type);

        if (!allowInApp && !allowEmail) {
            return null;
        }

        if (dedupeKey != null && !dedupeKey.isBlank()) {
            Instant windowStart = Instant.now().minus(5, ChronoUnit.MINUTES);
            if (notificationRepository.existsRecentDuplicate(recipient.getId(), dedupeKey, windowStart)) {
                return null;
            }
        }

        NotificationResponse persistedDto = null;
        if (allowInApp) {
            Notification entity = Notification.builder()
                    .recipient(recipient)
                    .actor(actor)
                    .workspace(workspace)
                    .type(type)
                    .title(truncate(title, 180))
                    .message(message)
                    .resourceType(resourceType)
                    .resourceId(resourceId)
                    .actionUrl(truncate(actionUrl, 300))
                    .dedupeKey(truncate(dedupeKey, 160))
                    .build();
            Notification saved = notificationRepository.save(entity);
            persistedDto = toResponse(saved);
            if (metrics != null) {
                metrics.incrementNotificationsPersisted();
            }
        }

        final NotificationResponse finalDto = persistedDto;
        final String recipientUserId = recipient.getId().toString();
        final String recipientEmail = recipient.getEmail();

        Runnable afterCommit = () -> {
            if (finalDto != null) {
                try {
                    messagingTemplate.convertAndSendToUser(
                            recipientUserId, "/queue/notifications", finalDto);
                    if (metrics != null) {
                        metrics.incrementRealtimeDispatched();
                    }
                } catch (Exception ex) {
                    log.warn("WebSocket push failed for notificationId={}: {}", finalDto.getId(), ex.getMessage());
                }
            }
            if (allowEmail) {
                try {
                    emailService.sendNotificationEmail(recipientEmail, title, message, actionUrl);
                } catch (Exception ex) {
                    log.warn("Email notification dispatch failed for recipientId={}: {}", recipientUserId, ex.getMessage());
                }
            }
        };

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    afterCommit.run();
                }
            });
        } else {
            afterCommit.run();
        }

        return persistedDto;
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> listNotifications(
            UUID userId, boolean unreadOnly, NotificationType type, Integer page, Integer size) {
        int safePage = page != null && page >= 0 ? page : 0;
        int safeSize = size != null && size > 0 ? Math.min(size, MAX_SIZE) : DEFAULT_SIZE;
        Pageable pageable = PageRequest.of(safePage, safeSize);
        Page<Notification> results = notificationRepository.findForRecipient(userId, unreadOnly, type, pageable);
        return PageResponse.from(results.map(this::toResponse));
    }

    @Transactional(readOnly = true)
    public long getUnreadCount(UUID userId) {
        return notificationRepository.countByRecipientIdAndReadFalse(userId);
    }

    @Transactional
    public NotificationResponse markAsRead(UUID notificationId, UUID userId) {
        Notification notification = notificationRepository.findByIdAndRecipientId(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found"));
        if (!notification.isRead()) {
            notification.setRead(true);
            notification.setReadAt(Instant.now());
            notification = notificationRepository.save(notification);
        }
        return toResponse(notification);
    }

    @Transactional
    public int markAllAsRead(UUID userId) {
        return notificationRepository.markAllReadForRecipient(userId, Instant.now());
    }

    @Transactional
    public void deleteNotification(UUID notificationId, UUID userId) {
        Notification notification = notificationRepository.findByIdAndRecipientId(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found"));
        notificationRepository.delete(notification);
    }

    private NotificationResponse toResponse(Notification n) {
        return NotificationResponse.builder()
                .id(n.getId())
                .recipientId(n.getRecipient().getId())
                .actorId(n.getActor() != null ? n.getActor().getId() : null)
                .actorName(n.getActor() != null ? n.getActor().getFullName() : "TeamFlow")
                .actorAvatarUrl(n.getActor() != null ? n.getActor().getAvatarUrl() : null)
                .workspaceId(n.getWorkspace() != null ? n.getWorkspace().getId() : null)
                .workspaceName(n.getWorkspace() != null ? n.getWorkspace().getName() : null)
                .type(n.getType())
                .title(n.getTitle())
                .message(n.getMessage())
                .resourceType(n.getResourceType())
                .resourceId(n.getResourceId())
                .actionUrl(n.getActionUrl())
                .read(n.isRead())
                .readAt(n.getReadAt())
                .createdAt(n.getCreatedAt())
                .build();
    }

    private String truncate(String val, int max) {
        if (val == null) return null;
        return val.length() <= max ? val : val.substring(0, max);
    }
}
