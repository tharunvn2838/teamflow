package com.teamflow.notification;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    @Query(
            value = "SELECT n FROM Notification n LEFT JOIN FETCH n.actor LEFT JOIN FETCH n.workspace "
                    + "WHERE n.recipient.id = :recipientId "
                    + "AND (:unreadOnly = false OR n.read = false) "
                    + "AND (:type IS NULL OR n.type = :type) "
                    + "ORDER BY n.createdAt DESC",
            countQuery = "SELECT COUNT(n) FROM Notification n "
                    + "WHERE n.recipient.id = :recipientId "
                    + "AND (:unreadOnly = false OR n.read = false) "
                    + "AND (:type IS NULL OR n.type = :type)")
    Page<Notification> findForRecipient(
            @Param("recipientId") UUID recipientId,
            @Param("unreadOnly") boolean unreadOnly,
            @Param("type") NotificationType type,
            Pageable pageable);

    long countByRecipientIdAndReadFalse(UUID recipientId);

    Optional<Notification> findByIdAndRecipientId(UUID id, UUID recipientId);

    @Query("SELECT COUNT(n) > 0 FROM Notification n WHERE n.recipient.id = :recipientId "
            + "AND n.dedupeKey = :dedupeKey AND n.createdAt >= :since")
    boolean existsRecentDuplicate(
            @Param("recipientId") UUID recipientId,
            @Param("dedupeKey") String dedupeKey,
            @Param("since") Instant since);

    @Modifying
    @Query("UPDATE Notification n SET n.read = true, n.readAt = :now "
            + "WHERE n.recipient.id = :recipientId AND n.read = false")
    int markAllReadForRecipient(@Param("recipientId") UUID recipientId, @Param("now") Instant now);
}
