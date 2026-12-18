package com.teamflow.common.health;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HealthServiceTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Mock
    private Environment environment;

    private HealthService healthService;

    @BeforeEach
    void setUp() {
        healthService = new HealthService(jdbcTemplate, environment);
        ReflectionTestUtils.setField(healthService, "applicationName", "teamflow-backend");
        ReflectionTestUtils.setField(healthService, "applicationVersion", "1.0.0");
    }

    @Test
    void checkHealthReportsUpWhenDatabaseAndFlywayRespond() {
        when(environment.getActiveProfiles()).thenReturn(new String[]{"dev"});
        when(jdbcTemplate.execute(any(ConnectionCallback.class)))
                .thenReturn(new String[]{"PostgreSQL", "16.14"});
        when(jdbcTemplate.queryForObject("SELECT 1", Integer.class)).thenReturn(1);
        when(jdbcTemplate.queryForObject(
                eq("SELECT version FROM flyway_schema_history WHERE success = true ORDER BY installed_rank DESC LIMIT 1"),
                eq(String.class)))
                .thenReturn("1");

        HealthStatusResponse result = healthService.checkHealth();

        assertThat(result.getStatus()).isEqualTo("UP");
        assertThat(result.getService()).isEqualTo("teamflow-backend");
        assertThat(result.getActiveProfile()).isEqualTo("dev");
        assertThat(result.getDatabase().getStatus()).isEqualTo("UP");
        assertThat(result.getDatabase().getProduct()).isEqualTo("PostgreSQL");
        assertThat(result.getDatabase().getFlywaySchemaVersion()).isEqualTo("1");
    }

    @Test
    void checkHealthReportsDegradedWhenDatabaseThrowsException() {
        when(environment.getActiveProfiles()).thenReturn(new String[0]);
        when(jdbcTemplate.execute(any(ConnectionCallback.class)))
                .thenThrow(new RuntimeException("Connection refused"));

        HealthStatusResponse result = healthService.checkHealth();

        assertThat(result.getStatus()).isEqualTo("DEGRADED");
        assertThat(result.getActiveProfile()).isEqualTo("default");
        assertThat(result.getDatabase().getStatus()).isEqualTo("DOWN");
        assertThat(result.getDatabase().getError()).contains("Connection refused");
    }
}
