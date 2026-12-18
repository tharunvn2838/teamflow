package com.teamflow.common.health;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;

/**
 * Response payload describing backend, PostgreSQL, and Flyway migration health.
 */
@Getter
@Builder
public class HealthStatusResponse {

    private final String status;
    private final String service;
    private final String version;
    private final String activeProfile;
    private final DatabaseHealth database;
    private final Instant timestamp;

    @Getter
    @Builder
    public static class DatabaseHealth {
        private final String status;
        private final String product;
        private final String version;
        private final String flywaySchemaVersion;
        private final String error;
    }
}
