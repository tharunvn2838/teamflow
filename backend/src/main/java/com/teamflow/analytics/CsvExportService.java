package com.teamflow.analytics;

import com.teamflow.analytics.AnalyticsDtos.WorkloadMemberItem;
import com.teamflow.task.Task;
import com.teamflow.task.TaskStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/**
 * Generates RFC-4180 CSV reports scoped to authorized workspace data
 * with OWASP CSV formula-injection neutralization.
 */
@Service
@RequiredArgsConstructor
public class CsvExportService {

    private final AnalyticsService analyticsService;

    public enum TaskReportType {
        ALL,
        COMPLETION,
        OVERDUE,
        FILTERED
    }

    public String exportTaskReportCsv(
            UUID workspaceId, UUID userId, AnalyticsFilter filter, TaskReportType reportType) {
        List<Task> tasks = analyticsService.getFilteredTasksForExport(workspaceId, userId, filter);
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        StringBuilder sb = new StringBuilder();
        sb.append("Task Key,Project Key,Project Name,Title,Status,Priority,Assignee,Due Date,Overdue,Created Date,Completed Date\n");

        for (Task t : tasks) {
            boolean isOverdue = t.getStatus() != TaskStatus.DONE
                    && t.getDueDate() != null
                    && t.getDueDate().isBefore(today);

            if (reportType == TaskReportType.COMPLETION && t.getStatus() != TaskStatus.DONE) {
                continue;
            }
            if (reportType == TaskReportType.OVERDUE && !isOverdue) {
                continue;
            }

            sb.append(csvCell(t.getTaskKey())).append(',')
                    .append(csvCell(t.getProject().getProjectKey())).append(',')
                    .append(csvCell(t.getProject().getName())).append(',')
                    .append(csvCell(t.getTitle())).append(',')
                    .append(csvCell(t.getStatus().name())).append(',')
                    .append(csvCell(t.getPriority().name())).append(',')
                    .append(csvCell(t.getAssignee() != null ? t.getAssignee().getFullName() : "Unassigned")).append(',')
                    .append(csvCell(t.getDueDate() != null ? t.getDueDate().toString() : "")).append(',')
                    .append(csvCell(isOverdue ? "YES" : "NO")).append(',')
                    .append(csvCell(t.getCreatedAt().atZone(ZoneOffset.UTC).toLocalDate().toString())).append(',')
                    .append(csvCell(t.getCompletedAt() != null
                            ? t.getCompletedAt().atZone(ZoneOffset.UTC).toLocalDate().toString()
                            : ""))
                    .append('\n');
        }
        return sb.toString();
    }

    public String exportWorkloadReportCsv(
            UUID workspaceId, UUID userId, AnalyticsFilter filter) {
        AnalyticsDtos.WorkloadAnalyticsResponse workload =
                analyticsService.getWorkloadAnalytics(workspaceId, userId, filter);

        StringBuilder sb = new StringBuilder();
        sb.append("Member Name,Assigned Tasks,Completed Tasks,Pending Tasks,Overdue Tasks\n");
        for (WorkloadMemberItem member : workload.getMembers()) {
            sb.append(csvCell(member.getFullName())).append(',')
                    .append(member.getAssignedTasks()).append(',')
                    .append(member.getCompletedTasks()).append(',')
                    .append(member.getPendingTasks()).append(',')
                    .append(member.getOverdueTasks())
                    .append('\n');
        }
        sb.append(csvCell("Unassigned")).append(',')
                .append(workload.getUnassignedTasks()).append(",0,")
                .append(workload.getUnassignedTasks()).append(",0\n");
        return sb.toString();
    }

    /**
     * Neutralizes formula injection (=, +, -, @, TAB, CR) per OWASP CSV Injection guidance
     * and applies standard RFC-4180 quoting.
     */
    public static String csvCell(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "\"\"";
        }
        String clean = raw.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ');
        String trimmedStart = clean.stripLeading();
        if (!trimmedStart.isEmpty()) {
            char first = trimmedStart.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@'
                    || clean.charAt(0) == '\t' || clean.charAt(0) == '\r') {
                clean = "'" + clean;
            }
        }
        return '"' + clean.replace("\"", "\"\"") + '"';
    }
}
