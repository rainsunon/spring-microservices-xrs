-- Baseline for reporting schema.
-- Keep identifiers lowercase and snake_case.

CREATE SCHEMA IF NOT EXISTS public;

-- (Optional) Common extensions
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";
CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- Timezone sanity (for dev shells)
-- SET TIME ZONE 'UTC';
