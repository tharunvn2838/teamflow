package com.teamflow.project;

import com.teamflow.auth.AuthenticatedUser;
import com.teamflow.common.dto.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Workspace-scoped project management and project membership REST APIs.
 */
@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/projects")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Projects", description = "Workspace-scoped project creation, editing, archiving, and membership")
public class ProjectController {

    private final ProjectService projectService;

    @PostMapping
    @Operation(summary = "Create a new project inside a workspace (ADMIN/OWNER)")
    public ResponseEntity<ApiResponse<ProjectResponse>> createProject(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId,
            @Valid @RequestBody CreateProjectRequest request) {
        ProjectResponse created = projectService.createProject(workspaceId, principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Project created", created));
    }

    @GetMapping
    @Operation(summary = "List projects in a workspace")
    public ResponseEntity<ApiResponse<List<ProjectResponse>>> listProjects(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId,
            @RequestParam(defaultValue = "false") boolean includeArchived) {
        return ResponseEntity.ok(ApiResponse.ok(
                projectService.listProjects(workspaceId, principal.userId(), includeArchived)));
    }

    @GetMapping("/{projectId}")
    @Operation(summary = "Get project details within a workspace")
    public ResponseEntity<ApiResponse<ProjectResponse>> getProject(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId,
            @PathVariable UUID projectId) {
        return ResponseEntity.ok(ApiResponse.ok(
                projectService.getProject(workspaceId, projectId, principal.userId())));
    }

    @PatchMapping("/{projectId}")
    @Operation(summary = "Update project details, lead, dates, status, and priority (ADMIN/OWNER)")
    public ResponseEntity<ApiResponse<ProjectResponse>> updateProject(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId,
            @PathVariable UUID projectId,
            @Valid @RequestBody UpdateProjectRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Project updated",
                projectService.updateProject(workspaceId, projectId, principal.userId(), request)));
    }

    @PostMapping("/{projectId}/archive")
    @Operation(summary = "Archive a project (ADMIN/OWNER)")
    public ResponseEntity<ApiResponse<ProjectResponse>> archiveProject(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId,
            @PathVariable UUID projectId) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Project archived",
                projectService.archiveProject(workspaceId, projectId, principal.userId())));
    }

    @PostMapping("/{projectId}/restore")
    @Operation(summary = "Restore an archived project to ACTIVE (ADMIN/OWNER)")
    public ResponseEntity<ApiResponse<ProjectResponse>> restoreProject(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId,
            @PathVariable UUID projectId) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Project restored",
                projectService.restoreProject(workspaceId, projectId, principal.userId())));
    }

    @DeleteMapping("/{projectId}")
    @Operation(summary = "Delete a project permanently (ADMIN/OWNER)")
    public ResponseEntity<ApiResponse<Void>> deleteProject(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId,
            @PathVariable UUID projectId) {
        projectService.deleteProject(workspaceId, projectId, principal.userId());
        return ResponseEntity.ok(ApiResponse.ok("Project deleted", null));
    }

    @GetMapping("/{projectId}/members")
    @Operation(summary = "List members assigned to a project")
    public ResponseEntity<ApiResponse<List<ProjectMemberResponse>>> listProjectMembers(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId,
            @PathVariable UUID projectId) {
        return ResponseEntity.ok(ApiResponse.ok(
                projectService.listProjectMembers(workspaceId, projectId, principal.userId())));
    }

    @PostMapping("/{projectId}/members")
    @Operation(summary = "Assign a workspace member to a project (ADMIN/OWNER)")
    public ResponseEntity<ApiResponse<ProjectMemberResponse>> addProjectMember(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId,
            @PathVariable UUID projectId,
            @Valid @RequestBody AddProjectMemberRequest request) {
        ProjectMemberResponse added = projectService.addProjectMember(
                workspaceId, projectId, principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Project member added", added));
    }

    @DeleteMapping("/{projectId}/members/{userId}")
    @Operation(summary = "Remove a member from a project (ADMIN/OWNER)")
    public ResponseEntity<ApiResponse<Void>> removeProjectMember(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID workspaceId,
            @PathVariable UUID projectId,
            @PathVariable UUID userId) {
        projectService.removeProjectMember(workspaceId, projectId, principal.userId(), userId);
        return ResponseEntity.ok(ApiResponse.ok("Project member removed", null));
    }
}
