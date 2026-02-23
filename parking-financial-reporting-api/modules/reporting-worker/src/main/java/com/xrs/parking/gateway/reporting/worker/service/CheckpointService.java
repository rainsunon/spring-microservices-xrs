package com.xrs.parking.gateway.reporting.worker.service;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import lombok.Builder;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Manages worker-side export checkpoints & cancellation flags.
 *
 * <p>
 * Use this to support long-running exports (resume, safe stop):
 * </p>
 * <ul>
 * <li>Persist the last processed cursor (e.g., timestamp/row) in
 * {@code report_job_checkpoint}.</li>
 * <li>Allow operators to request cancellation (sets
 * {@code cancel_requested=true}).</li>
 * <li>Clear checkpoint on terminal completion/failure.</li>
 * </ul>
 *
 * <p>
 * <b>Schema (suggested)</b> managed via Flyway:
 * </p>
 *
 * <pre>
 * CREATE TABLE IF NOT EXISTS report_job_checkpoint (
 *   tenant_id        varchar(128) NOT NULL,
 *   job_id           varchar(64)  NOT NULL,
 *   last_offset_ts   timestamptz  NULL,   -- the cursor (e.g., last started_at)
 *   last_row_num     bigint       NULL,   -- optional: number of rows flushed
 *   cancel_requested boolean      NOT NULL DEFAULT false,
 *   updated_at       timestamptz  NOT NULL DEFAULT now(),
 *   PRIMARY KEY (tenant_id, job_id)
 * );
 * </pre>
 */
@Slf4j
@Service
public class CheckpointService {

    private final NamedParameterJdbcTemplate jdbc;

    public CheckpointService(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
    }

    @Value
    @Builder
    public static class Checkpoint {
        String tenantId;
        String jobId;
        Instant lastOffsetTs;
        Long lastRowNum;
        boolean cancelRequested;
        Instant updatedAt;
    }

    private static final RowMapper<Checkpoint> ROW_MAPPER = (rs, n) -> Checkpoint.builder()
            .tenantId(rs.getString("tenant_id"))
            .jobId(rs.getString("job_id"))
            .lastOffsetTs(
                    rs.getTimestamp("last_offset_ts") == null ? null : rs.getTimestamp("last_offset_ts").toInstant())
            .lastRowNum(rs.getObject("last_row_num") == null ? null : rs.getLong("last_row_num"))
            .cancelRequested(rs.getBoolean("cancel_requested"))
            .updatedAt(rs.getTimestamp("updated_at").toInstant())
            .build();

    // ---------------- SQL ----------------

    private static final String UPSERT_SQL = """
            INSERT INTO report_job_checkpoint
              (tenant_id, job_id, last_offset_ts, last_row_num, cancel_requested, updated_at)
            VALUES
              (:tenant_id, :job_id, :last_ts, :last_row, FALSE, :now)
            ON CONFLICT (tenant_id, job_id) DO UPDATE SET
              last_offset_ts   = EXCLUDED.last_offset_ts,
              last_row_num     = EXCLUDED.last_row_num,
              updated_at       = EXCLUDED.updated_at
            """;

    private static final String SELECT_SQL = """
            SELECT tenant_id, job_id, last_offset_ts, last_row_num, cancel_requested, updated_at
            FROM report_job_checkpoint
            WHERE tenant_id = :tenant_id AND job_id = :job_id
            """;

    private static final String MARK_CANCEL_SQL = """
            UPDATE report_job_checkpoint
            SET cancel_requested = TRUE, updated_at = :now
            WHERE tenant_id = :tenant_id AND job_id = :job_id
            """;

    private static final String CLEAR_SQL = """
            DELETE FROM report_job_checkpoint
            WHERE tenant_id = :tenant_id AND job_id = :job_id
            """;

    // -------------- API -------------------

    /** Upsert the latest progress (idempotent). */
    @CacheEvict(cacheNames = "checkpoint", key = "#tenantId + ':' + #jobId")
    public void saveProgress(String tenantId, String jobId, Instant lastOffsetTs, Long lastRowNum, Instant now) {
        var p = new MapSqlParameterSource()
                .addValue("tenant_id", tenantId)
                .addValue("job_id", jobId)
                .addValue("last_ts", lastOffsetTs == null ? null : java.sql.Timestamp.from(lastOffsetTs))
                .addValue("last_row", lastRowNum)
                .addValue("now", java.sql.Timestamp.from(now));
        jdbc.update(UPSERT_SQL, p);
    }

    /** Fetch current checkpoint if exists. */
    @Cacheable(cacheNames = "checkpoint", key = "#tenantId + ':' + #jobId")
    public Optional<Checkpoint> load(String tenantId, String jobId) {
        var p = new MapSqlParameterSource()
                .addValue("tenant_id", tenantId)
                .addValue("job_id", jobId);
        try {
            return Optional.ofNullable(jdbc.queryForObject(SELECT_SQL, p, ROW_MAPPER));
        } catch (EmptyResultDataAccessException e) {
            return Optional.empty();
        }
    }

    /** Ask the worker to cancel (cooperative). */
    @CacheEvict(cacheNames = "checkpoint", key = "#tenantId + ':' + #jobId")
    public int requestCancel(String tenantId, String jobId, Instant now) {
        var p = new MapSqlParameterSource()
                .addValue("tenant_id", tenantId)
                .addValue("job_id", jobId)
                .addValue("now", java.sql.Timestamp.from(now));
        return jdbc.update(MARK_CANCEL_SQL, p);
    }

    /** Check if cancellation was requested. */
    public boolean isCancelRequested(String tenantId, String jobId) {
        return load(tenantId, jobId).map(Checkpoint::isCancelRequested).orElse(false);
    }

    /** Remove checkpoint (call on terminal COMPLETED/FAILED). */
    @CacheEvict(cacheNames = "checkpoint", key = "#tenantId + ':' + #jobId")
    public int clear(String tenantId, String jobId) {
        return jdbc.update(CLEAR_SQL, new MapSqlParameterSource()
                .addValue("tenant_id", tenantId)
                .addValue("job_id", jobId));
    }
}
