package com.teamflow.project;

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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
class ProjectAndTaskPostgresIT {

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
    void fullProjectTaskLabelSubtaskSearchAndIsolationInPostgres() throws Exception {
        String ownerJwt = registerAndLogin("Owner", "p4-owner@teamflow.dev");
        String outsiderJwt = registerAndLogin("Outsider", "p4-outsider@teamflow.dev");

        String wsId = objectMapper.readTree(
                        mockMvc.perform(post("/api/v1/workspaces")
                                        .header("Authorization", "Bearer " + ownerJwt)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"Phase 4 WS\"}"))
                                .andExpect(status().isCreated())
                                .andReturn().getResponse().getContentAsString())
                .path("data").path("id").asText();

        String projectId = objectMapper.readTree(
                        mockMvc.perform(post("/api/v1/workspaces/" + wsId + "/projects")
                                        .header("Authorization", "Bearer " + ownerJwt)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"Core API\",\"projectKey\":\"API\"}"))
                                .andExpect(status().isCreated())
                                .andReturn().getResponse().getContentAsString())
                .path("data").path("id").asText();

        String labelId = objectMapper.readTree(
                        mockMvc.perform(post("/api/v1/workspaces/" + wsId + "/labels")
                                        .header("Authorization", "Bearer " + ownerJwt)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"Backend\",\"color\":\"#6366f1\"}"))
                                .andExpect(status().isCreated())
                                .andReturn().getResponse().getContentAsString())
                .path("data").path("id").asText();

        String taskId = objectMapper.readTree(
                        mockMvc.perform(post("/api/v1/projects/" + projectId + "/tasks")
                                        .header("Authorization", "Bearer " + ownerJwt)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("""
                                                {
                                                  "title": "Implement PostgreSQL full filtering",
                                                  "priority": "URGENT",
                                                  "labelIds": ["%s"]
                                                }
                                                """.formatted(labelId)))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.data.taskKey").value("API-1"))
                                .andReturn().getResponse().getContentAsString())
                .path("data").path("id").asText();

        // Subtask creation & toggle
        String subtaskId = objectMapper.readTree(
                        mockMvc.perform(post("/api/v1/tasks/" + taskId + "/subtasks")
                                        .header("Authorization", "Bearer " + ownerJwt)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"title\":\"Add indexes\"}"))
                                .andExpect(status().isCreated())
                                .andReturn().getResponse().getContentAsString())
                .path("data").path("id").asText();

        mockMvc.perform(patch("/api/v1/tasks/" + taskId + "/subtasks/" + subtaskId)
                        .header("Authorization", "Bearer " + ownerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"completed\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.completed").value(true));

        // Search by taskKey + label filter
        mockMvc.perform(get("/api/v1/projects/" + projectId + "/tasks?search=API-1&labelIds=" + labelId)
                        .header("Authorization", "Bearer " + ownerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].taskKey").value("API-1"))
                .andExpect(jsonPath("$.data.items[0].completedSubtaskCount").value(1));

        // Cross-workspace outsider blocked
        mockMvc.perform(get("/api/v1/tasks/" + taskId)
                        .header("Authorization", "Bearer " + outsiderJwt))
                .andExpect(status().isForbidden());
    }

    private String registerAndLogin(String name, String email) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"%s\",\"email\":\"%s\",\"password\":\"StrongPassword1\"}".formatted(name, email)))
                .andExpect(status().isCreated());
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"StrongPassword1\"}".formatted(email)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode node = objectMapper.readTree(res.getResponse().getContentAsString());
        return node.path("data").path("accessToken").asText();
    }
}
