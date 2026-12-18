package com.teamflow.notification;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.UUID;

public interface NotificationDeliveryRecordRepository extends JpaRepository<NotificationDeliveryRecord, UUID> {

    @Modifying
    @Query(
            value = "INSERT INTO notification_delivery_records (id, recipient_id, task_id, reminder_kind, reminder_date, created_at) "
                    + "VALUES (gen_random_uuid(), :recipientId, :taskId, :kind, :reminderDate, NOW()) "
                    + "ON CONFLICT (recipient_id, task_id, reminder_kind, reminder_date) DO NOTHING",
            nativeQuery = true)
    int claimReminderDelivery(
            @Param("recipientId") UUID recipientId,
            @Param("taskId") UUID taskId,
            @Param("kind") String kind,
            @Param("reminderDate") LocalDate reminderDate);
}
