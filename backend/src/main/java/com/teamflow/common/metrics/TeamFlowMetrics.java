package com.teamflow.common.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * Application-level Micrometer metrics wrapper for notification delivery,
 * scheduled reminder claims, and authentication rate-limit enforcement.
 */
@Component
public class TeamFlowMetrics {

    private final Counter notificationsPersisted;
    private final Counter notificationsRealtimeDispatched;
    private final Counter remindersSent;
    private final Counter authRateLimited;

    public TeamFlowMetrics(ObjectProvider<MeterRegistry> meterRegistryProvider) {
        MeterRegistry registry = meterRegistryProvider.getIfAvailable();
        if (registry != null) {
            this.notificationsPersisted = Counter.builder("teamflow.notifications.persisted")
                    .description("Total notifications persisted to PostgreSQL")
                    .register(registry);
            this.notificationsRealtimeDispatched = Counter.builder("teamflow.notifications.realtime.dispatched")
                    .description("Total real-time STOMP notification pushes attempted")
                    .register(registry);
            this.remindersSent = Counter.builder("teamflow.reminders.sent")
                    .description("Total deadline reminders claimed and dispatched")
                    .register(registry);
            this.authRateLimited = Counter.builder("teamflow.auth.rate_limited")
                    .description("Total authentication requests rejected by sliding-window rate limiter")
                    .register(registry);
        } else {
            this.notificationsPersisted = null;
            this.notificationsRealtimeDispatched = null;
            this.remindersSent = null;
            this.authRateLimited = null;
        }
    }

    public void incrementNotificationsPersisted() {
        if (notificationsPersisted != null) {
            notificationsPersisted.increment();
        }
    }

    public void incrementRealtimeDispatched() {
        if (notificationsRealtimeDispatched != null) {
            notificationsRealtimeDispatched.increment();
        }
    }

    public void incrementRemindersSent() {
        if (remindersSent != null) {
            remindersSent.increment();
        }
    }

    public void incrementAuthRateLimited() {
        if (authRateLimited != null) {
            authRateLimited.increment();
        }
    }
}
