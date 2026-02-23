-- Checkpoint table: supports resume/cancel for long exports.

CREATE TABLE IF NOT EXISTS report_job_checkpoint (
    tenant_id        VARCHAR(128) NOT NULL,
    job_id           VARCHAR(64)  NOT NULL,
    last_offset_ts   TIMESTAMPTZ  NULL,   -- the cursor (e.g., last started_at processed)
    last_row_num     BIGINT       NULL,   -- rows flushed into CSV
    cancel_requested BOOLEAN      NOT NULL DEFAULT false,
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    PRIMARY KEY (tenant_id, job_id),
    CONSTRAINT fk_checkpoint_job
    FOREIGN KEY (tenant_id, job_id) REFERENCES report_job(tenant_id, job_id) ON DELETE CASCADE
);
