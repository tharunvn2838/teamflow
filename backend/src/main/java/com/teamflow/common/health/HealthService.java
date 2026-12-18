package com.teamflow.common.health;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.time.Instant;
import java.util.Arrays;

/**
 * Verifies live PostgreSQL database connectivity and Flyway schema migration state.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HealthService {

    private final JdbcTemplate jdbcTemplate;
    private final Environment environment;

    @Value("${spring.application.name:teamflow-backend}")
    private String applicationName;

    @Value("${app.version:1.0.0}")
    private String applicationVersion;

    public HealthStatusResponse checkHealth() {
        HealthStatusResponse.DatabaseHealth dbHealth = inspectDatabase();
        String overallStatus = "UP".equals(dbHealth.getStatus()) ? "UP" : "DEGRADED";

        String[] profiles = environment.getActiveProfiles();
        String activeProfile = profiles.length > 0 ? String.join(",", profiles) : "default";

        return HealthStatusResponse.builder()
                .status(overallStatus)
                .service(applicationName)
                .version(applicationVersion)
                .activeProfile(activeProfile)
                .database(dbHealth)
                .timestamp(Instant.now())
                .build();
    }

    private HealthStatusResponse.DatabaseHealth inspectDatabase() {
        try {
            String[] meta = jdbcTemplate.execute((Connection conn) -> {
                DatabaseMetaData data = conn.getMetaData();
                return new String[]{data.getDatabaseProductName(), data.getDatabaseProductVersion()};
            });

            Integer connectivityCheck = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            if (connectivityCheck == null || connectivityCheck != 1) {
                throw new IllegalStateException("Database connectivity query returned unexpected result");
            }

            String flywayVersion = jdbcTemplate.queryForObject(
                    "SELECT version FROM flyway_schema_history WHERE success = true ORDER BY installed_rank DESC LIMIT 1",
                    String.class
            );

            return HealthStatusResponse.DatabaseHealth.builder()
                    .status("UP")
                    .product(meta != null ? meta[0] : "PostgreSQL")
                    .version(meta != null ? meta[1] : "unknown")
                    .flywaySchemaVersion(flywayVersion)
                    .build();
        } catch (Exception ex) {
            log.warn("Database health check failed: {}", ex.getMessage());
            return HealthStatusResponse.DatabaseHealth.builder()
                    .status("DOWN")
                    .product("PostgreSQL")
                    .error(ex.getMessage())
                    .build();
        }
    }
}
