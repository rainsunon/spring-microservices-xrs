package com.xrs.parking.gateway.reporting.worker.job.listener;

import java.time.Instant;
import java.util.Objects;

import com.xrs.parking.gateway.reporting.worker.job.ReportExportJob;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * JDBC-based implementation of {@code ReportExportJob.ReportStateClient}.
 *
 * <p>
 * Updates the {@code report_job} table directly, using guarded SQL transitions
 * to avoid
 * illegal state changes and to be safe under concurrent workers.
 * </p>
 *
 * <p>
 * State rules (aligned with API repository):
 *
 * <pre>
 *   QUEUED  -> RUNNING | CANCELLED
 *   RUNNING -> COMPLETED | FAILED | CANCELLED
 *   (COMPLETED/FAILED/CANCELLED are terminal)
 * </pre>
 * </p>
 *
 * <p>
 * Notes:
 * <ul>
 * <li>All statements are <b>tenant-scoped</b> (tenant_id + job_id in
 * WHERE).</li>
 * <li>RUNNING update is idempotent (allowed when status already RUNNING).</li>
 * <li>COMPLETED/FAILED updates are idempotent too (allowed when already in
 * target state).</li>
 * </ul>
 * </p>
 */
@Slf4j
@Service
public class JobStatusUpdater implements ReportExportJob.ReportStateClient {

    private final NamedParameterJdbcTemplate jdbc;

    public JobStatusUpdater(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
    }

    // --- SQL (PostgreSQL)
    // ---------------------------------------------------------------

    private static final String UPDATE_TO_RUNNING_SQL = """
            UPDATE report_job
            SET status = 'RUNNING',
                started_at = COALESCE(started_at, :now),
                updated_at = :now
            WHERE tenant_id = :tenant_id AND job_id = :job_id
              AND (status = 'QUEUED' OR status = 'RUNNING')
            """;

    private static final String UPDATE_TO_COMPLETED_SQL = """
            UPDATE report_job
            SET status = 'COMPLETED',
                finished_at = COALESCE(finished_at, :now),
                updated_at = :now,
                s3_key = :s3_key,
                s3_etag = :s3_etag,
                s3_size_bytes = :s3_size_bytes,
                checksum_sha256 = :checksum_sha256,
                rows_exported = :rows_exported
            WHERE tenant_id = :tenant_id AND job_id = :job_id
              AND (status = 'RUNNING' OR status = 'COMPLETED')
            """;

    private static final String UPDATE_TO_FAILED_SQL = """
            UPDATE report_job
            SET status = 'FAILED',
                finished_at = COALESCE(finished_at, :now),
                updated_at = :now,
                error_code = :error_code,
                error_detail = :error_detail
            WHERE tenant_id = :tenant_id AND job_id = :job_id
              AND (status = 'RUNNING' OR status = 'FAILED')
            """;

    // --- API
    // ---------------------------------------------------------------------------

    @Override
    public void markRunning(String tenantId, String jobId, Instant now) {
        try {
            int updated = jdbc.update(UPDATE_TO_RUNNING_SQL, new MapSqlParameterSource()
                    .addValue("tenant_id", tenantId)
                    .addValue("job_id", jobId)
                    .addValue("now", java.sql.Timestamp.from(now)));
            if (updated == 0) {
                log.warn("markRunning no-op (illegal state or unknown job): tenant={}, jobId={}", tenantId, jobId);
            }
        } catch (DataAccessException e) {
            log.error("markRunning failed: tenant={}, jobId={}, err={}", tenantId, jobId, e.getMessage(), e);
            throw e;
        }
    }

    @Override
    public void markCompleted(String tenantId, String jobId, Instant now,
            String s3Key, String etag, long sizeBytes, String checksumSha256, long rows) {
        try {
            int updated = jdbc.update(UPDATE_TO_COMPLETED_SQL, new MapSqlParameterSource()
                    .addValue("tenant_id", tenantId)
                    .addValue("job_id", jobId)
                    .addValue("now", java.sql.Timestamp.from(now))
                    .addValue("s3_key", s3Key)
                    .addValue("s3_etag", etag)
                    .addValue("s3_size_bytes", sizeBytes)
                    .addValue("checksum_sha256", checksumSha256)
                    .addValue("rows_exported", rows));
            if (updated == 0) {
                log.warn("markCompleted no-op (illegal state or unknown job): tenant={}, jobId={}", tenantId, jobId);
            }
        } catch (DataAccessException e) {
            log.error("markCompleted failed: tenant={}, jobId={}, err={}", tenantId, jobId, e.getMessage(), e);
            throw e;
        }
    }

    @Override
    public void markFailed(String tenantId, String jobId, Instant now, String errorCode, String errorDetail) {
        try {
            int updated = jdbc.update(UPDATE_TO_FAILED_SQL, new MapSqlParameterSource()
                    .addValue("tenant_id", tenantId)
                    .addValue("job_id", jobId)
                    .addValue("now", java.sql.Timestamp.from(now))
                    .addValue("error_code", errorCode)
                    .addValue("error_detail", errorDetail));
            if (updated == 0) {
                log.warn("markFailed no-op (illegal state or unknown job): tenant={}, jobId={}", tenantId, jobId);
            }
        } catch (DataAccessException e) {
            log.error("markFailed failed: tenant={}, jobId={}, err={}", tenantId, jobId, e.getMessage(), e);
            throw e;
        }
    }
}
