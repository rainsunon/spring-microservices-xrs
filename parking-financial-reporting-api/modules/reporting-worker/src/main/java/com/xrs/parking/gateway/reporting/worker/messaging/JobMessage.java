package com.xrs.parking.gateway.reporting.worker.messaging;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.OffsetDateTime;
import java.util.Objects;

/**
 * Immutable DTO for messages arriving from SQS (created by the API).
 *
 * <p>
 * Fields are intentionally kept in sync with the API publisher:
 *
 * <pre>
 *   {
 *     "tenantId":   "t_123",
 *     "jobId":      "01J...ULID",
 *     "type":       "transactions",
 *     "from":       "2025-10-01T00:00:00Z",
 *     "to":         "2025-10-08T00:00:00Z",
 *     "format":     "CSV",
 *     "compression":"GZIP"
 *   }
 * </pre>
 * </p>
 *
 * <p>
 * Use {@link #fromJson(ObjectMapper, String)} to parse safely and validate.
 * </p>
 */
public final class JobMessage {

    private final String tenantId;
    private final String jobId;
    private final String type;
    private final OffsetDateTime from;
    private final OffsetDateTime to;
    private final String format; // CSV (future: PARQUET, etc.)
    private final String compression; // NONE / GZIP

    @JsonCreator
    public JobMessage(
            @JsonProperty(value = "tenantId", required = true) String tenantId,
            @JsonProperty(value = "jobId", required = true) String jobId,
            @JsonProperty(value = "type", required = true) String type,
            @JsonProperty(value = "from", required = true) OffsetDateTime from,
            @JsonProperty(value = "to", required = true) OffsetDateTime to,
            @JsonProperty(value = "format", required = true) String format,
            @JsonProperty(value = "compression", required = true) String compression) {
        this.tenantId = tenantNotBlank(tenantId);
        this.jobId = notBlank(jobId, "jobId");
        this.type = notBlank(type, "type");
        this.from = Objects.requireNonNull(from, "from");
        this.to = Objects.requireNonNull(to, "to");
        if (!from.isBefore(to)) {
            throw new IllegalArgumentException("'from' must be before 'to'");
        }
        this.format = notBlank(format, "format");
        this.compression = notBlank(compression, "compression");
    }

    /** Parse and validate a JSON payload into a {@link JobMessage}. */
    public static JobMessage fromJson(ObjectMapper om, String json) {
        try {
            return om.readValue(json, JobMessage.class);
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid SQS job payload: " + e.getMessage(), e);
        }
    }

    private static String notBlank(String v, String name) {
        if (v == null || v.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return v;
    }

    private static String tenantNotBlank(String v) {
        var s = notBlank(v, "tenantId");
        if (s.length() > 128) {
            throw new IllegalArgumentException("tenantId too long");
        }
        return s;
    }

    // Getters (immutable object)
    public String getTenantId() {
        return tenantId;
    }

    public String getJobId() {
        return jobId;
    }

    public String getType() {
        return type;
    }

    public OffsetDateTime getFrom() {
        return from;
    }

    public OffsetDateTime getTo() {
        return to;
    }

    public String getFormat() {
        return format;
    }

    public String getCompression() {
        return compression;
    }

    @Override
    public String toString() {
        return "JobMessage{tenantId='%s', jobId='%s', type='%s', from=%s, to=%s, format='%s', compression='%s'}"
                .formatted(tenantId, jobId, type, from, to, format, compression);
    }
}
