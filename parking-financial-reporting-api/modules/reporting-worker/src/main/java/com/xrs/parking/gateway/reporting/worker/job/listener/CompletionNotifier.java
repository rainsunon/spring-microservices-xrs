package com.xrs.parking.gateway.reporting.worker.job.listener;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xrs.parking.gateway.reporting.worker.util.HashingUtils;
import java.net.URI;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import lombok.Builder;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/**
 * Sends a signed webhook to the tenant after job completion (or failure).
 *
 * <h3>Behavior</h3>
 * <ul>
 * <li>Looks up tenant webhook in table {@code report_webhook}.</li>
 * <li>If active, POSTs JSON payload with <b>HMAC-SHA256</b> signature to the
 * configured URL.</li>
 * <li>Signature header: {@code X-Signature: sha256=<hex>}, body canonical
 * JSON.</li>
 * <li>Updates {@code last_test_at}/{@code last_test_status} (best-effort) for
 * diagnostics.</li>
 * </ul>
 *
 * <p>
 * Use from the Batch job listener or right after {@code markCompleted()} in the
 * worker flow.
 * </p>
 */
@Slf4j
@Service
public class CompletionNotifier {

    private final NamedParameterJdbcTemplate jdbc;
    private final RestClient http;
    private final ObjectMapper om;

    public CompletionNotifier(NamedParameterJdbcTemplate jdbc, ObjectMapper om) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
        this.om = Objects.requireNonNull(om, "om");
        this.http = RestClient.builder()
                .requestFactory(new JdkClientHttpRequestFactory()) // lightweight, no Netty
                .build();
    }

    // ---------------------- Public API
    // ----------------------------------------------------

    /**
     * Notify tenant about job completion (success).
     *
     * @param tenantId  tenant
     * @param jobId     job id
     * @param download  presigned URL (or an immutable S3 URL if you prefer serving
     *                  via API)
     * @param checksum  sha256 hex
     * @param rows      exported rows
     * @param sizeBytes uncompressed size
     */
    public void notifySuccess(String tenantId, String jobId, @Nullable URI download,
            @Nullable String checksum, @Nullable Long rows, @Nullable Long sizeBytes) {
        send(tenantId, JobEventPayload.success(tenantId, jobId, download, checksum, rows, sizeBytes));
    }

    /** Notify tenant about job failure (optional/if required by contract). */
    public void notifyFailure(String tenantId, String jobId, String errorCode, String errorDetail) {
        send(tenantId, JobEventPayload.failure(tenantId, jobId, errorCode, errorDetail));
    }

    // ---------------------- Core
    // ---------------------------------------------------------

    private void send(String tenantId, JobEventPayload payload) {
        var hook = findWebhook(tenantId);
        if (hook.isEmpty()) {
            log.info("No webhook configured for tenant={}, skipping notification", tenantId);
            return;
        }
        var w = hook.get();
        if (!w.active) {
            log.info("Webhook is inactive for tenant={}, skipping", tenantId);
            return;
        }

        try {
            String json = om.writeValueAsString(payload);
            String sig = "sha256=" + HashingUtils.hmacSha256Hex(w.secret, json);

            var resp = http.post()
                    .uri(w.url)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-Tenant-Id", tenantId)
                    .header("X-Signature", sig)
                    .body(json)
                    .retrieve()
                    .toBodilessEntity();

            // persisted diagnostic (best-effort)
            updateWebhookTest(tenantId, Instant.now(),
                    "HTTP " + resp.getStatusCode().value());
            log.info("Webhook delivered: tenant={}, status={}", tenantId, resp.getStatusCode());
        } catch (Exception e) {
            log.warn("Webhook delivery failed: tenant={}, err={}", tenantId, e.toString());
            updateWebhookTest(tenantId, Instant.now(), "ERR " + e.getClass().getSimpleName());
        }
    }

    // ---------------------- Persistence (minimal DAO)
    // ------------------------------------

    private Optional<WebhookRow> findWebhook(String tenantId) {
        try {
            var sql = """
                    SELECT url, secret, active
                    FROM report_webhook
                    WHERE tenant_id = :tenant_id
                    """;
            return jdbc.query(sql,
                    new MapSqlParameterSource("tenant_id", tenantId),
                    rs -> rs.next()
                            ? Optional.of(new WebhookRow(rs.getString("url"), rs.getString("secret"),
                                    rs.getBoolean("active")))
                            : Optional.empty());
        } catch (Exception e) {
            log.warn("Webhook lookup failed: tenant={}, err={}", tenantId, e.toString());
            return Optional.empty();
        }
    }

    private void updateWebhookTest(String tenantId, Instant at, String status) {
        try {
            jdbc.update("""
                    UPDATE report_webhook
                    SET last_test_at = :at, last_test_status = :status, updated_at = :at
                    WHERE tenant_id = :tenant_id
                    """,
                    new MapSqlParameterSource()
                            .addValue("tenant_id", tenantId)
                            .addValue("at", java.sql.Timestamp.from(at))
                            .addValue("status", status));
        } catch (Exception ignored) {
            // do not fail job because of metrics/diagnostic update
        }
    }

    // ---------------------- Types
    // --------------------------------------------------------

    private record WebhookRow(String url, String secret, boolean active) {
    }

    /**
     * Wire payload delivered to tenant webhook endpoint.
     * Keep small and stable; nulls are omitted (NON_NULL).
     */
    @Value
    @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class JobEventPayload {
        String event; // "report.completed" | "report.failed"
        String tenantId;
        String jobId;
        Instant occurredAt;

        // success fields
        URI downloadUrl;
        String checksumSha256;
        Long rows;
        Long sizeBytes;

        // failure fields
        String errorCode;
        String errorDetail;

        public static JobEventPayload success(String tenantId, String jobId, URI url,
                String checksum, Long rows, Long sizeBytes) {
            return JobEventPayload.builder()
                    .event("report.completed")
                    .tenantId(tenantId)
                    .jobId(jobId)
                    .occurredAt(Instant.now())
                    .downloadUrl(url)
                    .checksumSha256(checksum)
                    .rows(rows)
                    .sizeBytes(sizeBytes)
                    .build();
        }

        public static JobEventPayload failure(String tenantId, String jobId,
                String code, String detail) {
            return JobEventPayload.builder()
                    .event("report.failed")
                    .tenantId(tenantId)
                    .jobId(jobId)
                    .occurredAt(Instant.now())
                    .errorCode(code)
                    .errorDetail(detail)
                    .build();
        }
    }
}
