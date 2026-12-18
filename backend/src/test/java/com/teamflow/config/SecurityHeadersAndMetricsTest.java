package com.teamflow.config;

import com.teamflow.auth.JwtAuthenticationFilter;
import com.teamflow.auth.JwtService;
import com.teamflow.auth.CustomAccessDeniedHandler;
import com.teamflow.auth.CustomAuthenticationEntryPoint;
import com.teamflow.common.health.HealthController;
import com.teamflow.common.health.HealthService;
import com.teamflow.common.health.HealthStatusResponse;
import com.teamflow.common.metrics.TeamFlowMetrics;
import com.teamflow.user.UserRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = HealthController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, CustomAuthenticationEntryPoint.class, CustomAccessDeniedHandler.class})
class SecurityHeadersAndMetricsTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private HealthService healthService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private UserRepository userRepository;

    @Test
    void healthEndpointIncludesDefenseInDepthSecurityHeaders() throws Exception {
        when(healthService.checkHealth()).thenReturn(HealthStatusResponse.builder()
                .status("UP")
                .service("teamflow-backend")
                .version("1.0.0")
                .activeProfile("test")
                .database(HealthStatusResponse.DatabaseHealth.builder()
                        .status("UP")
                        .product("PostgreSQL")
                        .version("16.14")
                        .flywaySchemaVersion("6")
                        .build())
                .timestamp(Instant.now())
                .build());

        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "SAMEORIGIN"))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andExpect(header().exists("Content-Security-Policy"));
    }

    @Test
    void teamFlowMetricsIncrementsSafelyWithAndWithoutRegistry() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        @SuppressWarnings("unchecked")
        ObjectProvider<io.micrometer.core.instrument.MeterRegistry> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(registry);

        TeamFlowMetrics metrics = new TeamFlowMetrics(provider);
        metrics.incrementNotificationsPersisted();
        metrics.incrementRealtimeDispatched();
        metrics.incrementRemindersSent();
        metrics.incrementAuthRateLimited();

        assertThat(registry.counter("teamflow.notifications.persisted").count()).isEqualTo(1.0);
        assertThat(registry.counter("teamflow.notifications.realtime.dispatched").count()).isEqualTo(1.0);
        assertThat(registry.counter("teamflow.reminders.sent").count()).isEqualTo(1.0);
        assertThat(registry.counter("teamflow.auth.rate_limited").count()).isEqualTo(1.0);

        @SuppressWarnings("unchecked")
        ObjectProvider<io.micrometer.core.instrument.MeterRegistry> emptyProvider = mock(ObjectProvider.class);
        when(emptyProvider.getIfAvailable()).thenReturn(null);
        TeamFlowMetrics noOpMetrics = new TeamFlowMetrics(emptyProvider);
        noOpMetrics.incrementNotificationsPersisted();
        noOpMetrics.incrementAuthRateLimited();
    }
}
