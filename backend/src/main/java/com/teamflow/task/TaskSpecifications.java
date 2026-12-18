package com.teamflow.task;

import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Composable JPA Specifications for server-side PostgreSQL search and filtering on tasks.
 */
public final class TaskSpecifications {

    private TaskSpecifications() {
    }

    public static Specification<Task> filterTasks(
            UUID workspaceId,
            UUID projectId,
            String search,
            TaskStatus status,
            TaskPriority priority,
            UUID assigneeId,
            Boolean unassignedOnly,
            LocalDate dueFrom,
            LocalDate dueTo,
            List<UUID> labelIds) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (workspaceId != null) {
                predicates.add(cb.equal(root.get("workspace").get("id"), workspaceId));
            }
            if (projectId != null) {
                predicates.add(cb.equal(root.get("project").get("id"), projectId));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (priority != null) {
                predicates.add(cb.equal(root.get("priority"), priority));
            }
            if (Boolean.TRUE.equals(unassignedOnly)) {
                predicates.add(cb.isNull(root.get("assignee")));
            } else if (assigneeId != null) {
                predicates.add(cb.equal(root.get("assignee").get("id"), assigneeId));
            }
            if (dueFrom != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("dueDate"), dueFrom));
            }
            if (dueTo != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("dueDate"), dueTo));
            }

            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                Predicate titleMatch = cb.like(cb.lower(root.get("title")), pattern);
                Predicate keyMatch = cb.like(cb.lower(root.get("taskKey")), pattern);
                Predicate descMatch = cb.like(cb.lower(cb.coalesce(root.get("description"), "")), pattern);
                predicates.add(cb.or(titleMatch, keyMatch, descMatch));
            }

            if (labelIds != null && !labelIds.isEmpty() && query != null) {
                Subquery<UUID> subquery = query.subquery(UUID.class);
                Root<TaskLabel> tlRoot = subquery.from(TaskLabel.class);
                subquery.select(tlRoot.get("task").get("id"))
                        .where(
                                cb.equal(tlRoot.get("task").get("id"), root.get("id")),
                                tlRoot.get("label").get("id").in(labelIds)
                        );
                predicates.add(cb.exists(subquery));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
