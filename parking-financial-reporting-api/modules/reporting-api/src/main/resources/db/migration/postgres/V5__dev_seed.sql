-- Seed a tenant and a webhook for local dev.
-- Remove in production!

INSERT INTO report_webhook (tenant_id, url, secret, active)
VALUES ('t_demo', 'http://localhost:9999/webhook', 'dev-secret', true)
    ON CONFLICT (tenant_id) DO NOTHING;

-- Example queued job
INSERT INTO report_job (
    tenant_id, job_id, idempotency_key, report_type, status,
    request_from, request_to, format, compression
) VALUES (
             't_demo', '01JTESTJOB0000000000000000', 'demo-key-1', 'transactions', 'QUEUED',
             now() - INTERVAL '30 days', now(), 'CSV', 'NONE'
         ) ON CONFLICT DO NOTHING;
