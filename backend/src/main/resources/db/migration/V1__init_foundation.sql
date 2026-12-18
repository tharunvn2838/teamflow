-- =============================================================================
-- TeamFlow Flyway Migration V1: Database Extensions & Foundation Metadata
-- Phase 1 establishes PostgreSQL extensions and core audit/foundation metadata.
-- Domain tables are introduced sequentially in Phases 2, 3, 4, and 6.
-- =============================================================================

CREATE EXTENSION IF NOT EXISTS pgcrypto;

CREATE TABLE IF NOT EXISTS system_metadata (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    meta_key VARCHAR(100) NOT NULL UNIQUE,
    meta_value VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

INSERT INTO system_metadata (meta_key, meta_value)
VALUES ('schema.phase', '1-foundation')
ON CONFLICT (meta_key) DO NOTHING;
