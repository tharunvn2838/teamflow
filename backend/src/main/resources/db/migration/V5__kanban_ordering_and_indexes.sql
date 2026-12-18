-- =============================================================================
-- TeamFlow Flyway Migration V5: Kanban Column Ordering Index & Phase 5 Metadata
-- =============================================================================

CREATE INDEX IF NOT EXISTS idx_tasks_project_status_pos
    ON tasks (project_id, status, position ASC, id);

UPDATE system_metadata
SET meta_value = '5-kanban-dashboard', updated_at = NOW()
WHERE meta_key = 'schema.phase';
