-- =============================================================================
-- TeamFlow Flyway Migration V6: Comments, Mentions, Notifications, Preferences,
-- Watchers, Activity Events, Project Milestones & Reminder Idempotency
-- =============================================================================

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS timezone VARCHAR(64) NOT NULL DEFAULT 'UTC';

CREATE TABLE task_comments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id UUID NOT NULL,
    task_id UUID NOT NULL,
    author_id UUID NOT NULL,
    parent_comment_id UUID,
    body TEXT NOT NULL,
    edited BOOLEAN NOT NULL DEFAULT FALSE,
    edited_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_task_comments_task_ws FOREIGN KEY (task_id, workspace_id)
        REFERENCES tasks (id, workspace_id) ON DELETE CASCADE,
    CONSTRAINT fk_task_comments_author FOREIGN KEY (author_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_task_comments_parent FOREIGN KEY (parent_comment_id)
        REFERENCES task_comments (id) ON DELETE CASCADE
);

CREATE INDEX idx_task_comments_task_created ON task_comments (task_id, created_at ASC);
CREATE INDEX idx_task_comments_parent ON task_comments (parent_comment_id, created_at ASC);
CREATE INDEX idx_task_comments_ws_created ON task_comments (workspace_id, created_at DESC);

CREATE TABLE comment_mentions (
    comment_id UUID NOT NULL,
    workspace_id UUID NOT NULL,
    mentioned_user_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (comment_id, mentioned_user_id),
    CONSTRAINT fk_comment_mentions_comment FOREIGN KEY (comment_id)
        REFERENCES task_comments (id) ON DELETE CASCADE,
    CONSTRAINT fk_comment_mentions_workspace FOREIGN KEY (workspace_id)
        REFERENCES workspaces (id) ON DELETE CASCADE,
    CONSTRAINT fk_comment_mentions_user FOREIGN KEY (mentioned_user_id)
        REFERENCES users (id) ON DELETE CASCADE
);

CREATE INDEX idx_comment_mentions_user ON comment_mentions (mentioned_user_id, created_at DESC);

CREATE TABLE task_watchers (
    task_id UUID NOT NULL,
    workspace_id UUID NOT NULL,
    user_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (task_id, user_id),
    CONSTRAINT fk_task_watchers_task_ws FOREIGN KEY (task_id, workspace_id)
        REFERENCES tasks (id, workspace_id) ON DELETE CASCADE,
    CONSTRAINT fk_task_watchers_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE
);

CREATE INDEX idx_task_watchers_user_ws ON task_watchers (user_id, workspace_id);

CREATE TABLE notification_preferences (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL UNIQUE,
    task_assigned BOOLEAN NOT NULL DEFAULT TRUE,
    mentions BOOLEAN NOT NULL DEFAULT TRUE,
    comments_and_replies BOOLEAN NOT NULL DEFAULT TRUE,
    task_updates BOOLEAN NOT NULL DEFAULT TRUE,
    deadline_reminders BOOLEAN NOT NULL DEFAULT TRUE,
    workspace_invitations BOOLEAN NOT NULL DEFAULT TRUE,
    in_app_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    email_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    reminder_hours_before INTEGER NOT NULL DEFAULT 24,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_notification_prefs_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT chk_reminder_hours_positive CHECK (reminder_hours_before >= 1 AND reminder_hours_before <= 168)
);

CREATE TABLE notifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    recipient_id UUID NOT NULL,
    actor_id UUID,
    workspace_id UUID,
    type VARCHAR(48) NOT NULL,
    title VARCHAR(180) NOT NULL,
    message TEXT NOT NULL,
    resource_type VARCHAR(40),
    resource_id UUID,
    action_url VARCHAR(300),
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    read_at TIMESTAMPTZ,
    dedupe_key VARCHAR(160),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_notifications_recipient FOREIGN KEY (recipient_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_notifications_actor FOREIGN KEY (actor_id)
        REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_notifications_workspace FOREIGN KEY (workspace_id)
        REFERENCES workspaces (id) ON DELETE CASCADE
);

CREATE INDEX idx_notifications_recipient_unread ON notifications (recipient_id, is_read, created_at DESC);
CREATE INDEX idx_notifications_recipient_type ON notifications (recipient_id, type, created_at DESC);
CREATE INDEX idx_notifications_dedupe ON notifications (recipient_id, dedupe_key, created_at DESC);

CREATE TABLE notification_delivery_records (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    recipient_id UUID NOT NULL,
    task_id UUID NOT NULL,
    reminder_kind VARCHAR(32) NOT NULL,
    reminder_date DATE NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_delivery_recipient FOREIGN KEY (recipient_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_delivery_task FOREIGN KEY (task_id)
        REFERENCES tasks (id) ON DELETE CASCADE,
    CONSTRAINT uq_delivery_reminder UNIQUE (recipient_id, task_id, reminder_kind, reminder_date)
);

CREATE TABLE activity_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id UUID NOT NULL,
    project_id UUID,
    task_id UUID,
    actor_id UUID,
    action_type VARCHAR(48) NOT NULL,
    resource_type VARCHAR(32) NOT NULL,
    resource_id UUID NOT NULL,
    description VARCHAR(500) NOT NULL,
    metadata_json TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_activity_workspace FOREIGN KEY (workspace_id)
        REFERENCES workspaces (id) ON DELETE CASCADE,
    CONSTRAINT fk_activity_project FOREIGN KEY (project_id)
        REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT fk_activity_task FOREIGN KEY (task_id)
        REFERENCES tasks (id) ON DELETE CASCADE,
    CONSTRAINT fk_activity_actor FOREIGN KEY (actor_id)
        REFERENCES users (id) ON DELETE SET NULL
);

CREATE INDEX idx_activity_ws_created ON activity_events (workspace_id, created_at DESC);
CREATE INDEX idx_activity_project_created ON activity_events (project_id, created_at DESC);
CREATE INDEX idx_activity_task_created ON activity_events (task_id, created_at DESC);
CREATE INDEX idx_activity_ws_action ON activity_events (workspace_id, action_type, created_at DESC);

CREATE TABLE project_milestones (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id UUID NOT NULL,
    project_id UUID NOT NULL,
    title VARCHAR(160) NOT NULL,
    description TEXT,
    target_date DATE NOT NULL,
    completed BOOLEAN NOT NULL DEFAULT FALSE,
    completed_at TIMESTAMPTZ,
    created_by UUID,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_milestones_project_ws FOREIGN KEY (project_id, workspace_id)
        REFERENCES projects (id, workspace_id) ON DELETE CASCADE,
    CONSTRAINT fk_milestones_creator FOREIGN KEY (created_by)
        REFERENCES users (id) ON DELETE SET NULL
);

CREATE INDEX idx_milestones_project_date ON project_milestones (project_id, target_date ASC);
CREATE INDEX idx_milestones_ws_date ON project_milestones (workspace_id, target_date ASC);

UPDATE system_metadata
SET meta_value = '6-collaboration-analytics', updated_at = NOW()
WHERE meta_key = 'schema.phase';
