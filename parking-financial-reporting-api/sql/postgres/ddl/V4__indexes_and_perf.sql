-- Helpful indexes for list/status calls and housekeeping.

-- Recent jobs by tenant
CREATE INDEX IF NOT EXISTS ix_report_job_tenant_created
    ON report_job(tenant_id, created_at DESC);

-- Lookup by status inside a time frame
CREATE INDEX IF NOT EXISTS ix_report_job_tenant_status_updated
    ON report_job(tenant_id, status, updated_at DESC);

-- S3 cleanup/reporting by completed date
CREATE INDEX IF NOT EXISTS ix_report_job_finished
    ON report_job(status, finished_at);

-- Webhook lookups
CREATE INDEX IF NOT EXISTS ix_report_webhook_active
    ON report_webhook(active);
