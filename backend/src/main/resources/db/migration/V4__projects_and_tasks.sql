-- =============================================================================
-- TeamFlow Flyway Migration V4: Projects, Tasks, Labels & Subtasks
-- Enforces composite workspace isolation FKs across all project/task tables.
-- =============================================================================

CREATE TABLE projects (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id UUID NOT NULL,
    project_key VARCHAR(16) NOT NULL,
    name VARCHAR(120) NOT NULL,
    description TEXT,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    priority VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',
    lead_id UUID,
    start_date DATE,
    due_date DATE,
    next_task_number INTEGER NOT NULL DEFAULT 1,
    archived_at TIMESTAMPTZ,
    created_by UUID NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_projects_workspace FOREIGN KEY (workspace_id) REFERENCES workspaces (id) ON DELETE CASCADE,
    CONSTRAINT fk_projects_lead FOREIGN KEY (lead_id) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_projects_creator FOREIGN KEY (created_by) REFERENCES users (id),
    CONSTRAINT uq_projects_id_ws UNIQUE (id, workspace_id),
    CONSTRAINT uq_projects_ws_key UNIQUE (workspace_id, project_key),
    CONSTRAINT chk_projects_status CHECK (status IN ('PLANNED', 'ACTIVE', 'ON_HOLD', 'COMPLETED', 'ARCHIVED')),
    CONSTRAINT chk_projects_priority CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH', 'URGENT'))
);

CREATE INDEX idx_projects_workspace_status ON projects (workspace_id, status);
CREATE INDEX idx_projects_workspace_updated ON projects (workspace_id, updated_at DESC);

CREATE TABLE project_members (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id UUID NOT NULL,
    project_id UUID NOT NULL,
    user_id UUID NOT NULL,
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_project_members_project_ws FOREIGN KEY (project_id, workspace_id)
        REFERENCES projects (id, workspace_id) ON DELETE CASCADE,
    CONSTRAINT fk_project_members_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT uq_project_members_proj_user UNIQUE (project_id, user_id)
);

CREATE INDEX idx_project_members_user ON project_members (user_id);

CREATE TABLE tasks (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id UUID NOT NULL,
    project_id UUID NOT NULL,
    task_key VARCHAR(32) NOT NULL,
    title VARCHAR(200) NOT NULL,
    description TEXT,
    status VARCHAR(20) NOT NULL DEFAULT 'TODO',
    priority VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',
    priority_rank INTEGER NOT NULL DEFAULT 2,
    creator_id UUID NOT NULL,
    assignee_id UUID,
    due_date DATE,
    estimated_minutes INTEGER,
    position DOUBLE PRECISION NOT NULL DEFAULT 1000.0,
    completed_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_tasks_project_ws FOREIGN KEY (project_id, workspace_id)
        REFERENCES projects (id, workspace_id) ON DELETE CASCADE,
    CONSTRAINT fk_tasks_creator FOREIGN KEY (creator_id) REFERENCES users (id),
    CONSTRAINT fk_tasks_assignee FOREIGN KEY (assignee_id) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT uq_tasks_id_ws UNIQUE (id, workspace_id),
    CONSTRAINT uq_tasks_ws_key UNIQUE (workspace_id, task_key),
    CONSTRAINT chk_tasks_status CHECK (status IN ('TODO', 'IN_PROGRESS', 'IN_REVIEW', 'DONE')),
    CONSTRAINT chk_tasks_priority CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH', 'URGENT')),
    CONSTRAINT chk_tasks_estimated_minutes CHECK (estimated_minutes IS NULL OR estimated_minutes >= 0)
);

CREATE INDEX idx_tasks_ws_project_status ON tasks (workspace_id, project_id, status);
CREATE INDEX idx_tasks_ws_assignee_status ON tasks (workspace_id, assignee_id, status);
CREATE INDEX idx_tasks_assignee_due ON tasks (assignee_id, due_date);
CREATE INDEX idx_tasks_ws_due_date ON tasks (workspace_id, due_date);
CREATE INDEX idx_tasks_ws_priority_rank ON tasks (workspace_id, priority_rank DESC);
CREATE INDEX idx_tasks_ws_created ON tasks (workspace_id, created_at DESC);
CREATE INDEX idx_tasks_ws_updated ON tasks (workspace_id, updated_at DESC);

CREATE TABLE subtasks (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id UUID NOT NULL,
    task_id UUID NOT NULL,
    title VARCHAR(200) NOT NULL,
    completed BOOLEAN NOT NULL DEFAULT FALSE,
    position INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_subtasks_task_ws FOREIGN KEY (task_id, workspace_id)
        REFERENCES tasks (id, workspace_id) ON DELETE CASCADE
);

CREATE INDEX idx_subtasks_task_pos ON subtasks (task_id, position);

CREATE TABLE labels (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    workspace_id UUID NOT NULL,
    name VARCHAR(50) NOT NULL,
    color VARCHAR(20) NOT NULL DEFAULT '#6366f1',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_labels_workspace FOREIGN KEY (workspace_id) REFERENCES workspaces (id) ON DELETE CASCADE,
    CONSTRAINT uq_labels_id_ws UNIQUE (id, workspace_id)
);

CREATE UNIQUE INDEX uq_labels_ws_name_lower ON labels (workspace_id, LOWER(name));

CREATE TABLE task_labels (
    task_id UUID NOT NULL,
    label_id UUID NOT NULL,
    workspace_id UUID NOT NULL,
    PRIMARY KEY (task_id, label_id),
    CONSTRAINT fk_task_labels_task_ws FOREIGN KEY (task_id, workspace_id)
        REFERENCES tasks (id, workspace_id) ON DELETE CASCADE,
    CONSTRAINT fk_task_labels_label_ws FOREIGN KEY (label_id, workspace_id)
        REFERENCES labels (id, workspace_id) ON DELETE CASCADE
);

CREATE INDEX idx_task_labels_label ON task_labels (label_id);

UPDATE system_metadata
SET meta_value = '4-projects-tasks', updated_at = NOW()
WHERE meta_key = 'schema.phase';
