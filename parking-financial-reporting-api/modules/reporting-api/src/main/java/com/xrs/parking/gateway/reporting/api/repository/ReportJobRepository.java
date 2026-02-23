package com.xrs.parking.gateway.reporting.api.repository;

import com.xrs.parking.gateway.reporting.api.model.ReportJob;
import com.xrs.parking.gateway.reporting.api.model.ReportStatus;

import java.net.URI;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.*;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Repository;

/**
 * JDBC repository for <b>report_job</b> table.
 *
 * <p>
 * <b>Key properties</b>
 * </p>
 * <ul>
 * <li>All operations are <b>tenant-scoped</b>.</li>
 * <li>Status is stored as <b>VARCHAR</b> (no DB enums). Application uses
 * {@link ReportStatus}.</li>
 * <li>State transitions are enforced with SQL <b>WHERE</b> guards to avoid
 * illegal moves.</li>
 * <li>Idempotency is supported via a unique constraint on (tenant_id,
 * idempotency_key) or by a lookup.</li>
 * </ul>
 */
@Repository
public class ReportJobRepository {

        private final NamedParameterJdbcTemplate jdbc;

        public ReportJobRepository(NamedParameterJdbcTemplate jdbc) {
                this.jdbc = jdbc;
        }

        // -------------------------------------------------------------------------------------
        // Queries (PostgreSQL)
        // -------------------------------------------------------------------------------------

        private static final String SELECT_BASE = """
                        SELECT
                            job_id, tenant_id, report_type, params_json, idempotency_key,
                            status, created_at, updated_at, started_at, finished_at,
                            s3_key, s3_etag, s3_size_bytes, checksum_sha256, rows_exported,
                            error_code, error_detail
                        FROM report_job
                        """;

        private static final String INSERT_SQL = """
                        INSERT INTO report_job (
                           job_id, tenant_id, report_type, params_json, idempotency_key,
                           status, created_at, updated_at
                        ) VALUES (
                           :job_id, :tenant_id, :report_type, :params_json, :idempotency_key,
                           :status, :created_at, :updated_at
                        )
                        """;

        // Transition to RUNNING only from QUEUED; allow idempotent update if already
        // RUNNING
        private static final String UPDATE_TO_RUNNING_SQL = """
                        UPDATE report_job
                        SET status = 'RUNNING',
                            started_at = COALESCE(started_at, :now),
                            updated_at = :now
                        WHERE tenant_id = :tenant_id AND job_id = :job_id
                          AND (status = 'QUEUED' OR status = 'RUNNING')
                        """;

        // Transition to COMPLETED only from RUNNING; allow idempotent update if already
        // COMPLETED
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

        // Transition to FAILED only from RUNNING; (or remain FAILED idempotently)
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

        // Transition to CANCELLED from QUEUED or RUNNING; (or remain CANCELLED
        // idempotently)
        private static final String UPDATE_TO_CANCELLED_SQL = """
                        UPDATE report_job
                        SET status = 'CANCELLED',
                            finished_at = COALESCE(finished_at, :now),
                            updated_at = :now,
                            error_code = :reason_code,
                            error_detail = :reason_detail
                        WHERE tenant_id = :tenant_id AND job_id = :job_id
                          AND (status IN ('QUEUED','RUNNING') OR status = 'CANCELLED')
                        """;

        private static final String SELECT_BY_TENANT_JOBID = SELECT_BASE + """
                        WHERE tenant_id = :tenant_id AND job_id = :job_id
                        """;

        private static final String SELECT_BY_TENANT_IDEMPOTENCY = SELECT_BASE + """
                        WHERE tenant_id = :tenant_id AND idempotency_key = :idem_key
                        """;

        private static final String COUNT_LIST_SQL = """
                        SELECT count(*) FROM report_job
                        WHERE tenant_id = :tenant_id
                          AND (:status IS NULL OR status = :status)
                          AND (:type   IS NULL OR report_type = :type)
                          AND (:fromTs IS NULL OR created_at >= :fromTs)
                          AND (:toTs   IS NULL OR created_at <  :toTs)
                        """;

        private static final String LIST_SQL = SELECT_BASE + """
                        WHERE tenant_id = :tenant_id
                          AND (:status IS NULL OR status = :status)
                          AND (:type   IS NULL OR report_type = :type)
                          AND (:fromTs IS NULL OR created_at >= :fromTs)
                          AND (:toTs   IS NULL OR created_at <  :toTs)
                        ORDER BY created_at DESC
                        OFFSET :offset ROWS FETCH NEXT :limit ROWS ONLY
                        """;

        // -------------------------------------------------------------------------------------
        // Row mapper
        // -------------------------------------------------------------------------------------

        private static final class JobRowMapper implements RowMapper<ReportJob> {
                @Override
                public ReportJob mapRow(ResultSet rs, int rowNum) throws SQLException {
                        var b = ReportJob.builder()
                                        .jobId(rs.getString("job_id"))
                                        .tenantId(rs.getString("tenant_id"))
                                        .reportType(rs.getString("report_type"))
                                        .paramsJson(rs.getString("params_json"))
                                        .idempotencyKey(rs.getString("idempotency_key"))
                                        .status(ReportStatus.fromCode(rs.getString("status")))
                                        .createdAt(rs.getTimestamp("created_at").toInstant())
                                        .updatedAt(rs.getTimestamp("updated_at").toInstant());

                        var started = rs.getTimestamp("started_at");
                        if (started != null)
                                b.startedAt(started.toInstant());
                        var finished = rs.getTimestamp("finished_at");
                        if (finished != null)
                                b.finishedAt(finished.toInstant());

                        var s3Key = rs.getString("s3_key");
                        if (s3Key != null)
                                b.s3Key(s3Key);
                        var etag = rs.getString("s3_etag");
                        if (etag != null)
                                b.s3Etag(etag);
                        long size = rs.getLong("s3_size_bytes");
                        if (!rs.wasNull())
                                b.s3SizeBytes(size);
                        long rows = rs.getLong("rows_exported");
                        if (!rs.wasNull())
                                b.rowsExported(rows);

                        var checksum = rs.getString("checksum_sha256");
                        if (checksum != null)
                                b.checksumSha256(checksum);

                        var errCode = rs.getString("error_code");
                        if (errCode != null)
                                b.errorCode(errCode);
                        var errDetail = rs.getString("error_detail");
                        if (errDetail != null)
                                b.errorDetail(errDetail);

                        // downloadUrl is computed on the fly by service; never persisted
                        return b.build();
                }
        }

        private static final JobRowMapper ROW_MAPPER = new JobRowMapper();

        // -------------------------------------------------------------------------------------
        // CRUD / Transition methods
        // -------------------------------------------------------------------------------------

        /**
         * Extract job ID from constraint violation message for better error handling.
         */
        private static String extractJobIdFromMessage(String message) {
                // Parse message like "ERROR: duplicate key value violates unique constraint
                // \"uk_report_job_tenant_idemp\""
                if (message != null && message.contains("uk_report_job_tenant_idemp")) {
                        // Extract job ID from the message if possible
                        var parts = message.split("job_id=");
                        if (parts.length > 1) {
                                var jobIdPart = parts[1].split("\"")[0];
                                return jobIdPart.replaceAll("[^A-Za-z0-9._\\-]", "").substring(0, 32);
                        }
                }
                return null;
        }

        /**
         * Insert a freshly queued job (created by API).
         * The DB should have a unique index on (tenant_id, idempotency_key) to enforce
         * idempotency if used.
         */
        public void insertQueued(ReportJob job) {
                var p = new MapSqlParameterSource()
                                .addValue("job_id", job.jobId())
                                .addValue("tenant_id", job.tenantId())
                                .addValue("report_type", job.reportType())
                                .addValue("params_json", job.paramsJson())
                                .addValue("idempotency_key", job.idempotencyKey())
                                .addValue("status", job.statusCode())
                                .addValue("created_at", java.sql.Timestamp.from(job.createdAt()))
                                .addValue("updated_at", java.sql.Timestamp.from(job.updatedAt()));

                try {
                        jdbc.update(INSERT_SQL, p);
                } catch (DataIntegrityViolationException e) {
                        // Handle duplicate idempotency key constraint violation
                        throw new org.springframework.dao.DuplicateKeyException(
                                        "Duplicate job for same idempotency key. " +
                                                        "Use the existing job ID: "
                                                        + extractJobIdFromMessage(e.getMessage()),
                                        e);
                }
        }

        /**
         * Find job by tenant + id.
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
         * Lookup an existing job by idempotency key (if client retried the POST).
         * Returns the latest job with the same (tenant, idempotency_key).
         */
        public Optional<ReportJob> findByIdempotency(String tenantId, String idempotencyKey) {
                try {
                        var p = new MapSqlParameterSource()
                                        .addValue("tenant_id", tenantId)
                                        .addValue("idem_key", idempotencyKey);
                        return Optional.ofNullable(jdbc.queryForObject(SELECT_BY_TENANT_IDEMPOTENCY, p, ROW_MAPPER));
                } catch (EmptyResultDataAccessException e) {
                        return Optional.empty();
                }
        }

        /**
         * Mark job RUNNING. Allowed from QUEUED (or idempotent if already RUNNING).
         *
         * @return rows updated (0 if not updated due to illegal state or wrong
         *         tenant/id)
         */
        public int markRunning(String tenantId, String jobId, Instant now) {
                var p = new MapSqlParameterSource()
                                .addValue("tenant_id", tenantId)
                                .addValue("job_id", jobId)
                                .addValue("now", java.sql.Timestamp.from(now));
                return jdbc.update(UPDATE_TO_RUNNING_SQL, p);
        }

        /**
         * Mark job COMPLETED with result metadata. Allowed from RUNNING (or idempotent
         * if already COMPLETED).
         */
        public int markCompleted(String tenantId, String jobId, Instant now,
                        String s3Key, String s3Etag, @Nullable Long s3SizeBytes,
                        @Nullable String checksumSha256, @Nullable Long rowsExported) {
                var p = new MapSqlParameterSource()
                                .addValue("tenant_id", tenantId)
                                .addValue("job_id", jobId)
                                .addValue("now", java.sql.Timestamp.from(now))
                                .addValue("s3_key", s3Key)
                                .addValue("s3_etag", s3Etag)
                                .addValue("s3_size_bytes", s3SizeBytes)
                                .addValue("checksum_sha256", checksumSha256)
                                .addValue("rows_exported", rowsExported);
                return jdbc.update(UPDATE_TO_COMPLETED_SQL, p);
        }

        /**
         * Mark job FAILED with diagnostic code & message. Allowed from RUNNING (or
         * idempotent FAILED).
         */
        public int markFailed(String tenantId, String jobId, Instant now,
                        String errorCode, String errorDetail) {
                var p = new MapSqlParameterSource()
                                .addValue("tenant_id", tenantId)
                                .addValue("job_id", jobId)
                                .addValue("now", java.sql.Timestamp.from(now))
                                .addValue("error_code", errorCode)
                                .addValue("error_detail", errorDetail);
                return jdbc.update(UPDATE_TO_FAILED_SQL, p);
        }

        /**
         * Cancel job. Allowed from QUEUED or RUNNING (or idempotent CANCELLED).
         */
        public int cancel(String tenantId, String jobId, Instant now,
                        String reasonCode, String reasonDetail) {
                var p = new MapSqlParameterSource()
                                .addValue("tenant_id", tenantId)
                                .addValue("job_id", jobId)
                                .addValue("now", java.sql.Timestamp.from(now))
                                .addValue("reason_code", reasonCode)
                                .addValue("reason_detail", reasonDetail);
                return jdbc.update(UPDATE_TO_CANCELLED_SQL, p);
        }

        // -------------------------------------------------------------------------------------
        // Listing with filters & paging
        // -------------------------------------------------------------------------------------

        /**
         * Count jobs for tenant with optional filters (status/type/date range).
         */
        public long count(String tenantId, @Nullable String status, @Nullable String type,
                        @Nullable Instant from, @Nullable Instant to) {
                var p = new MapSqlParameterSource()
                                .addValue("tenant_id", tenantId)
                                .addValue("status", status)
                                .addValue("type", type)
                                .addValue("fromTs", from == null ? null : java.sql.Timestamp.from(from))
                                .addValue("toTs", to == null ? null : java.sql.Timestamp.from(to));
                return Optional.ofNullable(jdbc.queryForObject(COUNT_LIST_SQL, p, Long.class)).orElse(0L);
        }

        /**
         * List jobs with optional filters. Results are ordered by created_at DESC.
         *
         * @param offset zero-based row offset (page * size)
         * @param limit  number of rows to fetch
         */
        public List<ReportJob> list(String tenantId, @Nullable String status, @Nullable String type,
                        @Nullable Instant from, @Nullable Instant to,
                        int offset, int limit) {
                var p = new MapSqlParameterSource()
                                .addValue("tenant_id", tenantId)
                                .addValue("status", status)
                                .addValue("type", type)
                                .addValue("fromTs", from == null ? null : java.sql.Timestamp.from(from))
                                .addValue("toTs", to == null ? null : java.sql.Timestamp.from(to))
                                .addValue("offset", offset)
                                .addValue("limit", limit);
                return jdbc.query(LIST_SQL, p, ROW_MAPPER);
        }
}
