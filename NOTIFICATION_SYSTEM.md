# TeamFlow — Notification System & Scheduler

## 1. Notification Event Types (`NotificationType`)

| Type | Trigger | Category Preference Key |
|---|---|---|
| `TASK_ASSIGNED` | Task created with assignee or assigned from unassigned | `taskAssigned` |
| `TASK_REASSIGNED` | Existing task assignee changed | `taskAssigned` |
| `TASK_STATUS_CHANGED` | Task status transitioned (to watchers & assignee) | `taskUpdates` |
| `TASK_PRIORITY_CHANGED` | Task priority updated | `taskUpdates` |
| `TASK_DUE_DATE_CHANGED` | Task due date changed or rescheduled | `taskUpdates` |
| `USER_MENTIONED` | `@[Name](uuid)` mention inside comment create/edit | `mentions` |
| `TASK_COMMENTED` | New comment on a followed task | `commentsAndReplies` |
| `COMMENT_REPLY` | Direct 1-level reply to parent comment author | `commentsAndReplies` |
| `WORKSPACE_INVITATION` | Existing user invited to a workspace | `workspaceInvitations` |
| `WORKSPACE_ROLE_CHANGED` | Member role changed or ownership transferred | **Always active (security-critical)** |
| `DEADLINE_UPCOMING` | Task due today or within `reminderHoursBefore` | `deadlineReminders` |
| `DEADLINE_OVERDUE` | Open task past due date in assignee's timezone | `deadlineReminders` |

---

## 2. Generation, Deduplication & Preference Rules

1. **No Self-Notifications**: If `actor != null && actor.getId().equals(recipient.getId())`, notification generation is suppressed.
2. **Comment Priority Precedence**: When creating a comment, each mentioned user receives `USER_MENTIONED` once and is excluded from redundant `COMMENT_REPLY` or `TASK_COMMENTED` alerts for the same comment.
3. **Deduplication Key Window**: Rapid identical events sharing the same `dedupeKey` within 5 minutes are skipped via `existsRecentDuplicate`.
4. **Channel Preferences (`notification_preferences`)**:
   - `inAppEnabled` gates PostgreSQL inbox + WebSocket push.
   - `emailEnabled` gates `EmailService.sendNotificationEmail` (requires `spring.mail.host` or logs fallback when `app.auth.dev-log-links=true`).
   - `WORKSPACE_ROLE_CHANGED` cannot be disabled by category toggles.

---

## 3. Deadline Reminder Scheduler (`DeadlineReminderScheduler`)

- **Schedule**: Controlled by `app.reminders.enabled` (default `true`), `app.reminders.poll-interval-ms` (`300000` / 5 min), and `app.reminders.initial-delay-ms` (`60000`).
- **Timezone Awareness**: Evaluates `LocalDate.now(ZoneId.of(assignee.getTimezone()))` per recipient so `DUE_TODAY`, `UPCOMING`, and `OVERDUE` align with each user's configured timezone (`UTC` default).
- **Multi-Instance Safety**: Uses `notification_delivery_records` with unique constraint `uq_delivery_reminder (recipient_id, task_id, reminder_kind, reminder_date)` claimed via atomic PostgreSQL `INSERT ... ON CONFLICT DO NOTHING`. Only the winning instance persists and pushes the reminder.
