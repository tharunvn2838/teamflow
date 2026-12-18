# TeamFlow — Database Architecture & ER Design

## 1. Design Principles

- **Engine**: PostgreSQL 16
- **Primary Keys**: `UUID` generated server-side / via `gen_random_uuid()` (`pgcrypto`)
- **Migrations**: Strictly versioned via **Flyway** (`src/main/resources/db/migration/V{N}__{description}.sql`)
- **Auditability**: Standard `created_at` and `updated_at` (`TIMESTAMPTZ`) managed by `BaseEntity`
- **Concurrency Control**: Optimistic locking (`version BIGINT NOT NULL DEFAULT 0`) on mutable collaborative aggregates (`workspaces`, `projects`, `tasks`, `comments`)
- **Multi-Tenant Workspace Isolation**: Composite unique constraints `(id, workspace_id)` and composite foreign keys prevent cross-workspace links (for example, assigning a task in Workspace A to a project or label in Workspace B) at the database constraint level as well as in the service layer.

---

## 2. Complete Entity-Relationship Diagram

```mermaid
erDiagram
    users ||--o{ refresh_tokens : owns
    users ||--o{ email_verification_tokens : has
    users ||--o{ password_reset_tokens : requests
    users ||--o{ workspace_members : joins
    users ||--o{ notifications : receives
    users ||--o| notification_preferences : configures

    workspaces ||--o{ workspace_members : contains
    workspaces ||--o{ workspace_invitations : issues
    workspaces ||--o{ projects : owns
    workspaces ||--o{ labels : defines
    workspaces ||--o{ tasks : scopes
    workspaces ||--o{ activity_logs : records

    projects ||--o{ project_members : assigns
    projects ||--o{ tasks : organizes
    users ||--o{ project_members : participates

    tasks ||--o{ subtasks : breaks_into
    tasks ||--o{ task_labels : tagged_with
    labels ||--o{ task_labels : applied_to
    tasks ||--o{ comments : discusses
    users ||--o{ comments : authors
    users ||--o{ tasks : creates_or_assigned

    users {
        uuid id PK
        varchar email UK
        varchar password_hash
        varchar full_name
        varchar avatar_url
        boolean email_verified
        boolean active
        timestamptz created_at
        timestamptz updated_at
    }

    refresh_tokens {
        uuid id PK
        uuid user_id FK
        uuid token_family_id
        varchar token_hash UK
        timestamptz expires_at
        timestamptz revoked_at
        varchar replaced_by_hash
        varchar user_agent
        varchar ip_address
        timestamptz created_at
    }

    email_verification_tokens {
        uuid id PK
        uuid user_id FK
        varchar token_hash UK
        timestamptz expires_at
        timestamptz used_at
        timestamptz created_at
    }

    password_reset_tokens {
        uuid id PK
        uuid user_id FK
        varchar token_hash UK
        timestamptz expires_at
        timestamptz used_at
        timestamptz created_at
    }

    workspaces {
        uuid id PK
        varchar name
        varchar slug UK
        text description
        uuid owner_id FK
        bigint version
        timestamptz created_at
        timestamptz updated_at
    }

    workspace_members {
        uuid id PK
        uuid workspace_id FK
        uuid user_id FK
        varchar role
        timestamptz joined_at
    }

    workspace_invitations {
        uuid id PK
        uuid workspace_id FK
        varchar email
        varchar role
        varchar token_hash UK
        varchar status
        uuid invited_by FK
        timestamptz expires_at
        timestamptz created_at
    }

    projects {
        uuid id PK
        uuid workspace_id FK
        varchar project_key
        varchar name
        text description
        varchar status
        varchar priority
        date start_date
        date due_date
        integer next_task_number
        uuid created_by FK
        bigint version
        timestamptz created_at
        timestamptz updated_at
    }

    project_members {
        uuid id PK
        uuid project_id FK
        uuid user_id FK
        timestamptz assigned_at
    }

    tasks {
        uuid id PK
        uuid workspace_id FK
        uuid project_id FK
        varchar task_key
        varchar title
        text description
        varchar status
        varchar priority
        double precision position
        uuid creator_id FK
        uuid assignee_id FK
        date start_date
        date due_date
        integer estimated_minutes
        timestamptz completed_at
        bigint version
        timestamptz created_at
        timestamptz updated_at
    }

    subtasks {
        uuid id PK
        uuid task_id FK
        varchar title
        boolean completed
        integer position
        timestamptz created_at
        timestamptz updated_at
    }

    labels {
        uuid id PK
        uuid workspace_id FK
        varchar name
        varchar color
        timestamptz created_at
    }

    task_labels {
        uuid task_id PK_FK
        uuid label_id PK_FK
    }

    comments {
        uuid id PK
        uuid workspace_id FK
        uuid task_id FK
        uuid author_id FK
        text body
        boolean edited
        bigint version
        timestamptz created_at
        timestamptz updated_at
    }

    notifications {
        uuid id PK
        uuid workspace_id FK
        uuid recipient_id FK
        uuid actor_id FK
        varchar type
        varchar title
        text message
        varchar entity_type
        uuid entity_id
        boolean is_read
        timestamptz read_at
        timestamptz created_at
    }

    notification_preferences {
        uuid id PK
        uuid user_id FK_UK
        boolean on_task_assigned
        boolean on_comment_mention
        boolean on_deadline_reminder
        boolean on_workspace_invite
        boolean email_enabled
        timestamptz updated_at
    }

    activity_logs {
        uuid id PK
        uuid workspace_id FK
        uuid project_id FK
        uuid task_id FK
        uuid actor_id FK
        varchar action
        varchar entity_type
        uuid entity_id
        jsonb metadata
        timestamptz created_at
    }
```

---

## 3. Phased Flyway Migration Roadmap

Migrations are added strictly as each phase is implemented:

| Migration | Phase | Scope |
|---|---|---|
| `V1__init_foundation.sql` | Phase 1 | PostgreSQL `pgcrypto` extension and `system_metadata` foundation table to verify database connectivity & Flyway lifecycle |
| `V2__auth_and_users.sql` | Phase 2 | `users`, `refresh_tokens`, `email_verification_tokens`, `password_reset_tokens` |
| `V3__workspaces_and_rbac.sql` | Phase 3 | `workspaces` (with `default_member_role`, `allow_member_invites`, optimistic `version`), `workspace_members`, `workspace_invitations` (partial unique index on pending `(workspace_id, LOWER(email))`), `workspace_audit_logs` |
| `V4__projects_and_tasks.sql` | Phase 4 | `projects` (with `(id, workspace_id)` composite key & `next_task_number`), `project_members`, `tasks` (`priority_rank`, `completed_at`, optimistic `version`, search/filter/sort indexes), `subtasks`, `labels`, `task_labels` |
| `V5__kanban_ordering_and_indexes.sql` | Phase 5 | `idx_tasks_project_status_pos` covering index `(project_id, status, position ASC, id)` for Kanban board ordering & fractional midpoint moves; updates `system_metadata` `schema.phase` to `5-kanban-dashboard` |
| `V6__collaboration_and_analytics.sql` | Phase 6 | Adds `users.timezone`, `task_comments`, `comment_mentions`, `task_watchers`, `notification_preferences`, `notifications`, `notification_delivery_records`, `activity_events`, and `project_milestones`; sets `schema.phase` to `6-collaboration-analytics` |

---

## 4. Indexing & Query Optimization Strategy

- **Auth lookups**: Unique indexes on `users(email)` and SHA-256 `token_hash` columns.
- **Workspace isolation & membership**: Unique index on `workspace_members(workspace_id, user_id)` and `projects(workspace_id, project_key)`.
- **Task board & filtering**: Composite B-tree indexes on `tasks(workspace_id, status, position)`, `tasks(project_id, status)`, `tasks(workspace_id, assignee_id)`, `tasks(workspace_id, due_date)`, and unique `(workspace_id, task_key)`.
- **Full-text / pattern search**: Trigram / lowercase B-tree or GIN search index for title/description/taskKey queries (introduced with `tasks` in Phase 4).
- **Notifications & activity feeds**: Partial index on `notifications(recipient_id, is_read, created_at DESC)` and `activity_logs(workspace_id, created_at DESC)`.
