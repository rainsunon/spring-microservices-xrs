package com.xrs.parking.gateway.reporting.worker.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import lombok.Builder;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Repository;

/**
 * Worker-side JDBC repository for the {@code report_job} table.
 *
 * <h3>Purpose</h3>
 * <ul>
 * <li>Read a job by (tenantId, jobId) for diagnostic/verification
 * purposes.</li>
 * <li>Perform state transitions (RUNNING/COMPLETED/FAILED) with the same
 * guarded rules
 * as the API side to avoid illegal updates under concurrency.</li>
 * <li>Store S3 export metadata (key, ETag, size, checksum, rows) on
 * completion.</li>
 * </ul>
 *
 * <h3>Design</h3>
 * <ul>
 * <li><b>No JPA</b> — the project uses JDBC for predictable SQL and minimal
 * deps.</li>
 * <li><b>Tenant-scoped</b> — every query/update includes {@code tenant_id} and
 * {@code job_id}.</li>
 * <li><b>Idempotent transitions</b> — SQL WHERE clauses allow updating to the
 * same target state again
 * (e.g., RUNNING→RUNNING, COMPLETED→COMPLETED) to tolerate retries.</li>
 * <li><b>String statuses</b> — DB stores {@code status} as VARCHAR (no DB
 * enums).</li>
 * </ul>
 */
@Slf4j
@Repository
public class ReportJobRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public ReportJobRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
    }

    // -------------------------------------------------------------------------------------
    // Row view used internally by the worker
    // -------------------------------------------------------------------------------------

    /**
     * Minimal immutable view of a job row as needed by the worker.
     * Add fields here only if the worker truly needs them (keep the payload small).
     */
    @Value
    @Builder
    public static class ReportJob {
        String jobId;
        String tenantId;
        String status; // QUEUED / RUNNING / COMPLETED / FAILED / CANCELLED
        Instant createdAt;
        @Nullable
        Instant startedAt;
        @Nullable
        Instant finishedAt;

        // completion metadata
        @Nullable
        String s3Key;
        @Nullable
        String s3Etag;
        @Nullable
        Long s3SizeBytes;
        @Nullable
        String checksumSha256;
        @Nullable
        Long rowsExported;

        // diagnostics
        @Nullable
        String errorCode;
        @Nullable
        String errorDetail;
    }

    private static final RowMapper<ReportJob> ROW_MAPPER = new RowMapper<>() {
        @Override
        public ReportJob mapRow(ResultSet rs, int rowNum) throws SQLException {
            var created = rs.getTimestamp("created_at");
            var started = rs.getTimestamp("started_at");
            var finished = rs.getTimestamp("finished_at");
            Long size = rs.getObject("s3_size_bytes") == null ? null : rs.getLong("s3_size_bytes");
            Long rows = rs.getObject("rows_exported") == null ? null : rs.getLong("rows_exported");

            return ReportJob.builder()
                    .jobId(rs.getString("job_id"))
                    .tenantId(rs.getString("tenant_id"))
                    .status(rs.getString("status"))
                    .createdAt(created == null ? null : created.toInstant())
                    .startedAt(started == null ? null : started.toInstant())
                    .finishedAt(finished == null ? null : finished.toInstant())
                    .s3Key(rs.getString("s3_key"))
                    .s3Etag(rs.getString("s3_etag"))
                    .s3SizeBytes(size)
                    .checksumSha256(rs.getString("checksum_sha256"))
                    .rowsExported(rows)
                    .errorCode(rs.getString("error_code"))
                    .errorDetail(rs.getString("error_detail"))
                    .build();
        }
    };

    // -------------------------------------------------------------------------------------
    // SQL (PostgreSQL)
    // -------------------------------------------------------------------------------------

    private static final String SELECT_BASE = """
            SELECT
              job_id, tenant_id, status,
              created_at, started_at, finished_at,
              s3_key, s3_etag, s3_size_bytes, checksum_sha256, rows_exported,
              error_code, error_detail
            FROM report_job
            """;

    private static final String SELECT_BY_TENANT_JOBID = SELECT_BASE + """
            WHERE tenant_id = :tenant_id AND job_id = :job_id
            """;

    // RUNNING: allowed from QUEUED, or idempotent if already RUNNING
    private static final String UPDATE_TO_RUNNING_SQL = """
            UPDATE report_job
            SET status = 'RUNNING',
                started_at = COALESCE(started_at, :now),
                updated_at = :now
            WHERE tenant_id = :tenant_id AND job_id = :job_id
              AND (status = 'QUEUED' OR status = 'RUNNING')
            """;

    // COMPLETED: allowed from RUNNING, or idempotent if already COMPLETED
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

    // FAILED: allowed from RUNNING, or idempotent if already FAILED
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

    // -------------------------------------------------------------------------------------
    // Operations
    // -------------------------------------------------------------------------------------

    /**
     * Fetch a job for diagnostics or to double-check state before an update.
     */
    public Optional<ReportJob> findByTenantAndJobId(String tenantId, String jobId) {
        try {
            var p = new MapSqlParameterSource()
                    .addValue("tenant_id", tenantId)
                    .addValue("job_id", jobId);
            return Optional.ofNullable(jdbc.queryForObject(SELECT_BY_TENANT_JOBID, p, ROW_MAPPER));
        } catch (EmptyResultDataAccessException e) {
            return Optional.empty();
        }
    }

    /**
     * Mark job as RUNNING (idempotent). If the job is already RUNNING, this bumps
     * {@code updated_at}.
     *
     * @return number of rows updated (0 means either unknown job or illegal
     *         transition)
     */
    public int markRunning(String tenantId, String jobId, Instant now) {
        var p = new MapSqlParameterSource()
                .addValue("tenant_id", tenantId)
                .addValue("job_id", jobId)
                .addValue("now", java.sql.Timestamp.from(now));
        int n = jdbc.update(UPDATE_TO_RUNNING_SQL, p);
        if (n == 0) {
            log.warn("markRunning skipped (unknown job or illegal state): tenant={}, jobId={}", tenantId, jobId);
        }
        return n;
    }

    /**
     * Mark job as COMPLETED and store S3 metadata. Idempotent if already COMPLETED.
     *
     * @return number of rows updated (0 means either unknown job or illegal
     *         transition)
     */
    public int markCompleted(String tenantId, String jobId, Instant now,
            String s3Key, @Nullable String s3Etag,
            @Nullable Long s3SizeBytes, @Nullable String checksumSha256,
            @Nullable Long rowsExported) {
        var p = new MapSqlParameterSource()
                .addValue("tenant_id", tenantId)
                .addValue("job_id", jobId)
                .addValue("now", java.sql.Timestamp.from(now))
                .addValue("s3_key", s3Key)
                .addValue("s3_etag", s3Etag)
                .addValue("s3_size_bytes", s3SizeBytes)
                .addValue("checksum_sha256", checksumSha256)
                .addValue("rows_exported", rowsExported);
        int n = jdbc.update(UPDATE_TO_COMPLETED_SQL, p);
        if (n == 0) {
            log.warn("markCompleted skipped (unknown job or illegal state): tenant={}, jobId={}", tenantId, jobId);
        }
        return n;
    }

    /**
     * Mark job as FAILED with diagnostic code & detail. Idempotent if already
     * FAILED.
     *
     * @return number of rows updated (0 means either unknown job or illegal
     *         transition)
     */
    public int markFailed(String tenantId, String jobId, Instant now,
            String errorCode, @Nullable String errorDetail) {
        var p = new MapSqlParameterSource()
                .addValue("tenant_id", tenantId)
                .addValue("job_id", jobId)
                .addValue("now", java.sql.Timestamp.from(now))
                .addValue("error_code", errorCode)
                .addValue("error_detail", errorDetail);
        int n = jdbc.update(UPDATE_TO_FAILED_SQL, p);
        if (n == 0) {
            log.warn("markFailed skipped (unknown job or illegal state): tenant={}, jobId={}", tenantId, jobId);
        }
        return n;
    }
}
