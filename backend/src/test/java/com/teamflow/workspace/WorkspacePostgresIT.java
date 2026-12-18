package com.teamflow.workspace;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
        properties = {
                "app.auth.jwt-secret=integration-test-256-bit-jwt-signing-secret-key-for-postgresql"
        }
)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class WorkspacePostgresIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("teamflow")
            .withUsername("postgres")
            .withPassword("postgres");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void enforcesMultiTenantIsolationRbacAndInvitationFlowInPostgres() throws Exception {
        String ownerJwt = registerAndLogin("Owner", "ws-owner@teamflow.dev");
        String inviteeJwt = registerAndLogin("Invitee", "ws-invitee@teamflow.dev");
        String outsiderJwt = registerAndLogin("Outsider", "ws-outsider@teamflow.dev");

        // 1. Owner creates workspace
        MvcResult createRes = mockMvc.perform(post("/api/v1/workspaces")
                        .header("Authorization", "Bearer " + ownerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Core Engineering\",\"description\":\"Main workspace\"}"))
                .andExpect(status().isCreated())
                .andReturn();

        String workspaceId = objectMapper.readTree(createRes.getResponse().getContentAsString())
                .path("data").path("id").asText();

        // 2. Outsider cannot view workspace (403)
        mockMvc.perform(get("/api/v1/workspaces/" + workspaceId)
                        .header("Authorization", "Bearer " + outsiderJwt))
                .andExpect(status().isForbidden());

        // 3. Owner invites invitee as MEMBER
        MvcResult invRes = mockMvc.perform(post("/api/v1/workspaces/" + workspaceId + "/invitations")
                        .header("Authorization", "Bearer " + ownerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ws-invitee@teamflow.dev\",\"role\":\"MEMBER\"}"))
                .andExpect(status().isCreated())
                .andReturn();

        String invitationId = objectMapper.readTree(invRes.getResponse().getContentAsString())
                .path("data").path("id").asText();

        // 4. Invitee sees pending invitation and accepts by ID
        mockMvc.perform(get("/api/v1/invitations/me")
                        .header("Authorization", "Bearer " + inviteeJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(invitationId));

        mockMvc.perform(post("/api/v1/invitations/id/" + invitationId + "/accept")
                        .header("Authorization", "Bearer " + inviteeJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentUserRole").value("MEMBER"));

        // 5. MEMBER cannot delete workspace (403), OWNER cannot leave while sole owner (409)
        mockMvc.perform(delete("/api/v1/workspaces/" + workspaceId)
                        .header("Authorization", "Bearer " + inviteeJwt))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/workspaces/" + workspaceId + "/leave")
                        .header("Authorization", "Bearer " + ownerJwt))
                .andExpect(status().isConflict());

        // 6. OWNER can delete workspace cleanly
        mockMvc.perform(delete("/api/v1/workspaces/" + workspaceId)
                        .header("Authorization", "Bearer " + ownerJwt))
                .andExpect(status().isOk());
    }

    private String registerAndLogin(String name, String email) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "%s",
                                  "email": "%s",
                                  "password": "StrongPassword1"
                                }
                                """.formatted(name, email)))
                .andExpect(status().isCreated());

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "password": "StrongPassword1"
                                }
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode node = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        return node.path("data").path("accessToken").asText();
    }
}
