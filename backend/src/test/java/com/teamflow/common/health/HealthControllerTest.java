package com.teamflow.common.health;

import com.teamflow.auth.CustomAccessDeniedHandler;
import com.teamflow.auth.CustomAuthenticationEntryPoint;
import com.teamflow.auth.JwtAuthenticationFilter;
import com.teamflow.auth.JwtService;
import com.teamflow.config.CorsConfig;
import com.teamflow.config.SecurityConfig;
import com.teamflow.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(HealthController.class)
@Import({
        SecurityConfig.class,
        CorsConfig.class,
        JwtAuthenticationFilter.class,
        CustomAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class
})
class HealthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private HealthService healthService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private UserRepository userRepository;

    @Test
    void getHealthReturnsOperationalPayloadWhenDatabaseIsUp() throws Exception {
        HealthStatusResponse response = HealthStatusResponse.builder()
                .status("UP")
                .service("teamflow-backend")
                .version("1.0.0")
                .activeProfile("dev")
                .database(HealthStatusResponse.DatabaseHealth.builder()
                        .status("UP")
                        .product("PostgreSQL")
                        .version("16.14")
                        .flywaySchemaVersion("2")
                        .build())
                .timestamp(Instant.now())
                .build();

        when(healthService.checkHealth()).thenReturn(response);

        mockMvc.perform(get("/api/v1/health")
                        .header("Origin", "http://localhost:5173"))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Correlation-ID"))
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("UP"))
                .andExpect(jsonPath("$.data.database.status").value("UP"))
                .andExpect(jsonPath("$.data.database.flywaySchemaVersion").value("2"));
    }

    @Test
    void getHealthReturnsServiceUnavailableWhenDatabaseIsDown() throws Exception {
        HealthStatusResponse response = HealthStatusResponse.builder()
                .status("DEGRADED")
                .service("teamflow-backend")
                .version("1.0.0")
                .activeProfile("dev")
                .database(HealthStatusResponse.DatabaseHealth.builder()
                        .status("DOWN")
                        .product("PostgreSQL")
                        .error("Connection refused")
                        .build())
                .timestamp(Instant.now())
                .build();

        when(healthService.checkHealth()).thenReturn(response);

        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.data.status").value("DEGRADED"))
                .andExpect(jsonPath("$.data.database.status").value("DOWN"));
    }

    @Test
    void protectedEndpointRejectsUnauthenticatedRequestsWithUnauthorizedJson() throws Exception {
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));
    }
}
