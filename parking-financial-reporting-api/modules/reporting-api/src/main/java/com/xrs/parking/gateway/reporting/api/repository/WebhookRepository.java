package com.xrs.parking.gateway.reporting.api.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Optional;

import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * JDBC repository for <b>report_webhook</b> table.
 *
 * <p>
 * Responsibilities:
 * </p>
 * <ul>
 * <li>Upsert webhook configuration per tenant (URL, secret, active).</li>
 * <li>Fetch current configuration (secret can be redacted by service
 * layer).</li>
 * <li>Store last test/attempt metadata for diagnostics (optional).</li>
 * </ul>
 */
@Repository
public class WebhookRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public WebhookRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // -------------------------------------------------------------------------------------
    // SQL
    // -------------------------------------------------------------------------------------

    private static final String SELECT_SQL = """
            SELECT tenant_id, url, secret, active,
                   created_at, updated_at, last_test_at, last_test_status
            FROM report_webhook
            WHERE tenant_id = :tenant_id
            """;

    /**
     * Upsert (insert or update) the webhook row for the tenant.
     * Postgres specific: ON CONFLICT on the PK/unique tenant_id.
     */
    private static final String UPSERT_SQL = """
            INSERT INTO report_webhook (tenant_id, url, secret, active, created_at, updated_at)
            VALUES (:tenant_id, :url, :secret, :active, :now, :now)
            ON CONFLICT (tenant_id)
            DO UPDATE SET
              url = EXCLUDED.url,
              secret = EXCLUDED.secret,
              active = EXCLUDED.active,
              updated_at = EXCLUDED.updated_at
            """;

    private static final String UPDATE_TEST_RESULT_SQL = """
            UPDATE report_webhook
            SET last_test_at = :at,
                last_test_status = :status,
                updated_at = :at
            WHERE tenant_id = :tenant_id
            """;

    // -------------------------------------------------------------------------------------
    // Row mapper + model
    // -------------------------------------------------------------------------------------

    /**
     * Simple data carrier for repository boundary; service maps it to API view.
     */
    public static final class WebhookRow {
        public final String tenantId;
        public final String url;
        /**
         * Raw secret as stored; service layer decides on hashing/encryption and
         * redaction.
         */
        public final String secret;
        public final boolean active;
        public final Instant createdAt;
        public final Instant updatedAt;
        public final Instant lastTestAt;
        public final String lastTestStatus;

        public WebhookRow(String tenantId, String url, String secret, boolean active,
                Instant createdAt, Instant updatedAt, Instant lastTestAt, String lastTestStatus) {
            this.tenantId = tenantId;
            this.url = url;
            this.secret = secret;
            this.active = active;
            this.createdAt = createdAt;
            this.updatedAt = updatedAt;
            this.lastTestAt = lastTestAt;
            this.lastTestStatus = lastTestStatus;
        }
    }

    private static final class WebhookRowMapper implements RowMapper<WebhookRow> {
        @Override
        public WebhookRow mapRow(ResultSet rs, int rowNum) throws SQLException {
            var created = rs.getTimestamp("created_at");
            var updated = rs.getTimestamp("updated_at");
            var lastTest = rs.getTimestamp("last_test_at");
            return new WebhookRow(
                    rs.getString("tenant_id"),
                    rs.getString("url"),
                    rs.getString("secret"),
                    rs.getBoolean("active"),
                    created == null ? null : created.toInstant(),
                    updated == null ? null : updated.toInstant(),
                    lastTest == null ? null : lastTest.toInstant(),
                    rs.getString("last_test_status"));
        }
    }

    private static final WebhookRowMapper ROW_MAPPER = new WebhookRowMapper();

    // -------------------------------------------------------------------------------------
    // Operations
    // -------------------------------------------------------------------------------------

    /**
     * Fetch the current webhook configuration for a tenant.
     */
    public Optional<WebhookRow> findByTenant(String tenantId) {
        try {
            var p = new MapSqlParameterSource().addValue("tenant_id", tenantId);
            return Optional.ofNullable(jdbc.queryForObject(SELECT_SQL, p, ROW_MAPPER));
        } catch (EmptyResultDataAccessException e) {
            return Optional.empty();
        }
    }

    /**
     * Upsert webhook configuration for the tenant. If no row exists, it is created;
     * otherwise it's updated (URL, secret, active).
     *
     * <p>
     * <b>Security note:</b> If you plan to store the secret hashed or encrypted,
     * perform that transformation in the service layer before calling this method.
     * </p>
     */
    public void upsert(String tenantId, String url, String secret, boolean active, Instant now) {
        var p = new MapSqlParameterSource()
                .addValue("tenant_id", tenantId)
                .addValue("url", url)
                .addValue("secret", secret)
                .addValue("active", active)
                .addValue("now", java.sql.Timestamp.from(now));
        jdbc.update(UPSERT_SQL, p);
    }

    /**
     * Update test results after attempting to deliver a webhook validation ping.
     * Store timestamp and a short status string (e.g., "200 OK", "TLS_ERROR").
     */
    public int updateTestResult(String tenantId, Instant at, String status) {
        var p = new MapSqlParameterSource()
                .addValue("tenant_id", tenantId)
                .addValue("at", java.sql.Timestamp.from(at))
                .addValue("status", status);
        return jdbc.update(UPDATE_TEST_RESULT_SQL, p);
    }
}
