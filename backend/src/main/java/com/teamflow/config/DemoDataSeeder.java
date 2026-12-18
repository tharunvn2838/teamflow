package com.teamflow.config;

import com.teamflow.activity.ActivityEventService;
import com.teamflow.comment.TaskComment;
import com.teamflow.comment.TaskCommentRepository;
import com.teamflow.project.Project;
import com.teamflow.project.ProjectMember;
import com.teamflow.project.ProjectMemberRepository;
import com.teamflow.project.ProjectMilestone;
import com.teamflow.project.ProjectMilestoneRepository;
import com.teamflow.project.ProjectRepository;
import com.teamflow.project.ProjectStatus;
import com.teamflow.task.Label;
import com.teamflow.task.LabelRepository;
import com.teamflow.task.Subtask;
import com.teamflow.task.SubtaskRepository;
import com.teamflow.task.Task;
import com.teamflow.task.TaskLabel;
import com.teamflow.task.TaskLabelId;
import com.teamflow.task.TaskLabelRepository;
import com.teamflow.task.TaskPriority;
import com.teamflow.task.TaskRepository;
import com.teamflow.task.TaskStatus;
import com.teamflow.user.User;
import com.teamflow.user.UserRepository;
import com.teamflow.workspace.Workspace;
import com.teamflow.workspace.WorkspaceMember;
import com.teamflow.workspace.WorkspaceMemberRepository;
import com.teamflow.workspace.WorkspaceRepository;
import com.teamflow.workspace.WorkspaceRole;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

/**
 * Idempotent sample dataset seeder strictly gated behind the {@code demo} Spring profile.
 * Never activates under {@code prod} or {@code test}.
 */
@Slf4j
@Component
@Profile("demo")
@RequiredArgsConstructor
public class DemoDataSeeder implements ApplicationRunner {

    private static final String DEMO_WORKSPACE_SLUG = "acme-product-engineering";

    private final UserRepository userRepository;
    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceMemberRepository workspaceMemberRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final ProjectMilestoneRepository milestoneRepository;
    private final LabelRepository labelRepository;
    private final TaskRepository taskRepository;
    private final TaskLabelRepository taskLabelRepository;
    private final SubtaskRepository subtaskRepository;
    private final TaskCommentRepository commentRepository;
    private final ActivityEventService activityEventService;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.demo.seed-password:DemoFlow!2026}")
    private String demoSeedPassword;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (workspaceRepository.existsBySlug(DEMO_WORKSPACE_SLUG)) {
            log.info("Demo workspace '{}' already present; skipping idempotent seed.", DEMO_WORKSPACE_SLUG);
            return;
        }

        String encodedPassword = passwordEncoder.encode(demoSeedPassword);

        User owner = ensureUser("alex.rivera@teamflow.demo", "Alex Rivera", encodedPassword, "America/New_York");
        User admin = ensureUser("priya.nair@teamflow.demo", "Priya Nair", encodedPassword, "UTC");
        User member = ensureUser("sam.chen@teamflow.demo", "Sam Chen", encodedPassword, "America/Los_Angeles");
        User viewer = ensureUser("dana.reed@teamflow.demo", "Dana Reed", encodedPassword, "Europe/London");

        Workspace workspace = workspaceRepository.save(Workspace.builder()
                .name("Acme Product Engineering")
                .slug(DEMO_WORKSPACE_SLUG)
                .description("Reference demo workspace showcasing multi-project delivery, Kanban sprints, milestones, and analytics.")
                .owner(owner)
                .defaultMemberRole(WorkspaceRole.MEMBER)
                .allowMemberInvites(false)
                .build());

        addMember(workspace, owner, WorkspaceRole.OWNER);
        addMember(workspace, admin, WorkspaceRole.ADMIN);
        addMember(workspace, member, WorkspaceRole.MEMBER);
        addMember(workspace, viewer, WorkspaceRole.VIEWER);

        Label backendLabel = labelRepository.save(Label.builder().workspace(workspace).name("Backend").color("#4f46e5").build());
        Label frontendLabel = labelRepository.save(Label.builder().workspace(workspace).name("Frontend").color("#0284c7").build());
        Label securityLabel = labelRepository.save(Label.builder().workspace(workspace).name("Security").color("#dc2626").build());
        Label uxLabel = labelRepository.save(Label.builder().workspace(workspace).name("UX").color("#16a34a").build());

        LocalDate today = LocalDate.now();
        Project corePlatform = projectRepository.save(Project.builder()
                .workspace(workspace)
                .projectKey("CORE")
                .name("Core Platform v2")
                .description("Authentication hardening, zero-downtime migrations, and real-time notifications.")
                .status(ProjectStatus.ACTIVE)
                .priority(TaskPriority.HIGH)
                .lead(owner)
                .startDate(today.minusDays(21))
                .dueDate(today.plusDays(24))
                .nextTaskNumber(6)
                .createdBy(owner)
                .build());

        Project webExperience = projectRepository.save(Project.builder()
                .workspace(workspace)
                .projectKey("WEB")
                .name("Web App Redesign")
                .description("Kanban UX polish, responsive navigation, and executive reporting.")
                .status(ProjectStatus.ACTIVE)
                .priority(TaskPriority.MEDIUM)
                .lead(admin)
                .startDate(today.minusDays(14))
                .dueDate(today.plusDays(35))
                .nextTaskNumber(4)
                .createdBy(admin)
                .build());

        for (User u : List.of(owner, admin, member)) {
            projectMemberRepository.save(ProjectMember.builder().workspace(workspace).project(corePlatform).user(u).build());
            projectMemberRepository.save(ProjectMember.builder().workspace(workspace).project(webExperience).user(u).build());
        }

        milestoneRepository.save(ProjectMilestone.builder()
                .workspace(workspace).project(corePlatform)
                .title("Security & Load Benchmark Sign-off")
                .description("Complete OWASP checklist, CSP headers, and 50-VU load benchmark.")
                .targetDate(today.plusDays(5))
                .createdBy(owner)
                .build());
        milestoneRepository.save(ProjectMilestone.builder()
                .workspace(workspace).project(webExperience)
                .title("GA Release Candidate")
                .description("Verify WCAG 2.2 AA contrast and Playwright multi-user E2E suite.")
                .targetDate(today.plusDays(14))
                .createdBy(admin)
                .build());

        Task t1 = saveTask(workspace, corePlatform, "CORE-1", "Harden JWT cookie rotation & CSP",
                "Enforce strict Content-Security-Policy and verify refresh replay revocation.",
                TaskStatus.DONE, TaskPriority.URGENT, owner, owner, today.minusDays(3), 120, 1000.0,
                Instant.now().minus(2, ChronoUnit.DAYS), List.of(securityLabel, backendLabel));
        Task t2 = saveTask(workspace, corePlatform, "CORE-2", "Verify PostgreSQL EXPLAIN ANALYZE plans",
                "Validate composite workspace indexes on task search and analytics queries.",
                TaskStatus.IN_REVIEW, TaskPriority.HIGH, owner, admin, today.plusDays(1), 90, 1000.0,
                null, List.of(backendLabel));
        Task t3 = saveTask(workspace, corePlatform, "CORE-3", "Configure Prometheus & Actuator probes",
                "Expose authenticated /actuator/prometheus metrics with HikariCP counters.",
                TaskStatus.IN_PROGRESS, TaskPriority.HIGH, admin, member, today.plusDays(3), 180, 1000.0,
                null, List.of(backendLabel));
        Task t4 = saveTask(workspace, corePlatform, "CORE-4", "Automate pg_dump restore drill",
                "Validate isolated database backup and clean Flyway recovery script.",
                TaskStatus.TODO, TaskPriority.MEDIUM, owner, owner, today.minusDays(1), 60, 1000.0,
                null, List.of(securityLabel));
        Task t5 = saveTask(workspace, corePlatform, "CORE-5", "Finalize OpenAPI & Postman collection",
                "Publish verified REST schemas and Postman environment variables.",
                TaskStatus.TODO, TaskPriority.LOW, admin, null, today.plusDays(9), 75, 2000.0,
                null, List.of(backendLabel));
        Task t6 = saveTask(workspace, webExperience, "WEB-1", "Split Recharts vendor bundle",
                "Configure Vite manualChunks so initial route bundle stays compact.",
                TaskStatus.DONE, TaskPriority.HIGH, admin, member, today.minusDays(1), 90, 1000.0,
                Instant.now().minus(1, ChronoUnit.DAYS), List.of(frontendLabel));
        Task t7 = saveTask(workspace, webExperience, "WEB-2", "Audit dark mode contrast ratios",
                "Verify Kanban cards, status badges, and command palette across light/dark modes.",
                TaskStatus.IN_PROGRESS, TaskPriority.MEDIUM, owner, admin, today.plusDays(4), 120, 1000.0,
                null, List.of(frontendLabel, uxLabel));
        Task t8 = saveTask(workspace, webExperience, "WEB-3", "Add Playwright multi-user E2E workflow",
                "Cover registration, workspace invites, Kanban move, mentions, and CSV export.",
                TaskStatus.IN_REVIEW, TaskPriority.HIGH, member, member, today.plusDays(2), 240, 1000.0,
                null, List.of(frontendLabel));

        subtaskRepository.save(Subtask.builder().workspace(workspace).task(t2).title("Capture task filter EXPLAIN ANALYZE").completed(true).position(0).build());
        subtaskRepository.save(Subtask.builder().workspace(workspace).task(t2).title("Verify notification unread index scan").completed(false).position(1).build());
        subtaskRepository.save(Subtask.builder().workspace(workspace).task(t7).title("Check 390px mobile Kanban overflow").completed(true).position(0).build());

        commentRepository.save(TaskComment.builder()
                .workspace(workspace)
                .task(t2)
                .author(owner)
                .body("Please capture actual PostgreSQL 16 query timings before updating PERFORMANCE_REPORT.md.")
                .build());
        commentRepository.save(TaskComment.builder()
                .workspace(workspace)
                .task(t8)
                .author(admin)
                .body("Great progress on the multi-context browser verification suite!")
                .build());

        activityEventService.record(workspace, corePlatform.getId(), null, owner,
                "WORKSPACE_CREATED", "WORKSPACE", workspace.getId(),
                "Initialized Acme Product Engineering demo workspace", Map.of("slug", DEMO_WORKSPACE_SLUG));
        activityEventService.record(workspace, corePlatform.getId(), t1.getId(), owner,
                "TASK_COMPLETED", "TASK", t1.getId(),
                "Completed " + t1.getTaskKey() + ": " + t1.getTitle(), Map.of("taskKey", t1.getTaskKey()));
        activityEventService.record(workspace, webExperience.getId(), t6.getId(), member,
                "TASK_COMPLETED", "TASK", t6.getId(),
                "Completed " + t6.getTaskKey() + ": " + t6.getTitle(), Map.of("taskKey", t6.getTaskKey()));

        log.info("Seeded TeamFlow demo workspace '{}' (projects=2, tasks=8, users=4).", DEMO_WORKSPACE_SLUG);
    }

    private User ensureUser(String email, String fullName, String encodedPassword, String timezone) {
        return userRepository.findByEmailIgnoreCase(email).orElseGet(() -> userRepository.save(User.builder()
                .email(email)
                .fullName(fullName)
                .passwordHash(encodedPassword)
                .emailVerified(true)
                .active(true)
                .timezone(timezone)
                .build()));
    }

    private void addMember(Workspace workspace, User user, WorkspaceRole role) {
        workspaceMemberRepository.save(WorkspaceMember.builder()
                .workspace(workspace)
                .user(user)
                .role(role)
                .build());
    }

    private Task saveTask(
            Workspace workspace,
            Project project,
            String key,
            String title,
            String description,
            TaskStatus status,
            TaskPriority priority,
            User creator,
            User assignee,
            LocalDate dueDate,
            int estimatedMinutes,
            double position,
            Instant completedAt,
            List<Label> labels) {
        Task task = taskRepository.save(Task.builder()
                .workspace(workspace)
                .project(project)
                .taskKey(key)
                .title(title)
                .description(description)
                .status(status)
                .priority(priority)
                .priorityRank(priority.getRank())
                .creator(creator)
                .assignee(assignee)
                .dueDate(dueDate)
                .estimatedMinutes(estimatedMinutes)
                .position(position)
                .completedAt(completedAt)
                .build());
        for (Label label : labels) {
            taskLabelRepository.save(TaskLabel.builder()
                    .id(new TaskLabelId(task.getId(), label.getId()))
                    .task(task)
                    .label(label)
                    .workspace(workspace)
                    .build());
        }
        return task;
    }
}
