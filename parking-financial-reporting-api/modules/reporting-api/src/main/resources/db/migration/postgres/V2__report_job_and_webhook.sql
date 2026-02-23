-- Core job + webhook tables.
-- NOTE: We store status as VARCHAR and do NOT enforce enumerated sets at DB layer
-- (per project rule: statuses enforced by application enums).

CREATE TABLE IF NOT EXISTS report_job (
                                          tenant_id           VARCHAR(128) NOT NULL,
    job_id              VARCHAR(64)  NOT NULL,   -- ULID/UUID/string
    idempotency_key     VARCHAR(128) NULL,       -- unique per tenant if provided
    report_type         VARCHAR(48)  NOT NULL,   -- e.g. "transactions"
    status              VARCHAR(24)  NOT NULL,   -- QUEUED/RUNNING/COMPLETED/FAILED/CANCELLED
    request_from        TIMESTAMPTZ  NOT NULL,
    request_to          TIMESTAMPTZ  NOT NULL,
    format              VARCHAR(16)  NOT NULL,   -- "CSV" (future: PARQUET)
    compression         VARCHAR(16)  NOT NULL,   -- "NONE"|"GZIP"
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    started_at          TIMESTAMPTZ  NULL,
    finished_at         TIMESTAMPTZ  NULL,

    -- completion metadata
    s3_key              TEXT         NULL,
    s3_etag             TEXT         NULL,
    s3_size_bytes       BIGINT       NULL,
    checksum_sha256     VARCHAR(128) NULL,
    rows_exported       BIGINT       NULL,

    -- failure metadata
    error_code          VARCHAR(64)  NULL,
    error_detail        TEXT         NULL,

    PRIMARY KEY (tenant_id, job_id)
);

-- Update timestamp trigger (dev-friendly; optional)
CREATE OR REPLACE FUNCTION trg_touch_updated_at() RETURNS trigger AS $$
BEGIN
  NEW.updated_at := now();
RETURN NEW;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_report_job_touch ON report_job;
CREATE TRIGGER trg_report_job_touch
    BEFORE UPDATE ON report_job
    FOR EACH ROW EXECUTE FUNCTION trg_touch_updated_at();


-- Webhook configuration per tenant (optional feature)
CREATE TABLE IF NOT EXISTS report_webhook (
                                              tenant_id         VARCHAR(128) PRIMARY KEY,
    url               TEXT         NOT NULL,
    secret            TEXT         NOT NULL,        -- HMAC secret (store securely in prod)
    active            BOOLEAN      NOT NULL DEFAULT true,
    last_test_at      TIMESTAMPTZ  NULL,
    last_test_status  VARCHAR(64)  NULL,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now()
    );

DROP TRIGGER IF EXISTS trg_report_webhook_touch ON report_webhook;
CREATE TRIGGER trg_report_webhook_touch
    BEFORE UPDATE ON report_webhook
    FOR EACH ROW EXECUTE FUNCTION trg_touch_updated_at();


-- Idempotency: prevent duplicate jobs for same tenant + idempotency key
CREATE UNIQUE INDEX IF NOT EXISTS ux_report_job_tenant_idemp
    ON report_job(tenant_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;
