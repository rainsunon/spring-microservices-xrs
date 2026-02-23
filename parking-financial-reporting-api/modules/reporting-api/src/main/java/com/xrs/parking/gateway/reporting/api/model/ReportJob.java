
package com.xrs.parking.gateway.reporting.api.model;

import java.net.URI;
import java.time.Instant;
import java.util.Objects;

/**
 * Immutable domain model for a report job (API read/write boundary).
 *
 * <p>
 * This class represents the <b>logical state</b> of a job. It does not carry
 * ORM/JPA
 * annotations because the project uses JDBC/JdbcTemplate. Persist it via row
 * mappers.
 * </p>
 *
 * <h3>Key design points</h3>
 * <ul>
 * <li>Immutability: state changes return a <b>new instance</b> (functional
 * style).</li>
 * <li>Transition validation is enforced against
 * {@link ReportStatus#canTransitionTo(ReportStatus)}.</li>
 * <li>Timestamps: {@code createdAt} set once; {@code updatedAt} bumps on any
 * change;
 * {@code startedAt}/{@code finishedAt} are set by transitions.</li>
 * <li>Storage: DB stores {@code status} as VARCHAR using
 * {@link ReportStatus#code()}.</li>
 * </ul>
 */
public final class ReportJob {

    // ---- Identity & tenancy ----------------------------------------------------

    /** Stable job identifier (e.g., ULID). */
    private final String jobId;
    /** Owner tenant. Every API operation is tenant-scoped. */
    private final String tenantId;

    // ---- Request metadata ------------------------------------------------------

    /** Logical type (e.g., "transactions"). */
    private final String reportType;
    /** Request parameter JSON (frozen snapshot used by worker). */
    private final String paramsJson;
    /** Optional idempotency key used to deduplicate create requests. */
    private final String idempotencyKey;

    // ---- State & timing --------------------------------------------------------

    /** Current status (in-memory). Persist {@link #statusCode()} to DB. */
    private final ReportStatus status;
    /** Creation timestamp (UTC). */
    private final Instant createdAt;
    /** Last modification timestamp (UTC). */
    private final Instant updatedAt;
    /** When the worker started processing (UTC). */
    private final Instant startedAt;
    /** When the job completed/failed/cancelled (UTC). */
    private final Instant finishedAt;

    // ---- Result metadata (populated when available) ----------------------------

    /** S3 object key (no scheme/bucket). */
    private final String s3Key;
    /** S3 ETag returned by PUT/MPU completion. */
    private final String s3Etag;
    /** Uncompressed size in bytes (if tracked). */
    private final Long s3SizeBytes;
    /** SHA-256 checksum (hex) computed while writing the export. */
    private final String checksumSha256;
    /** Number of rows exported. */
    private final Long rowsExported;
    /** Optional short-lived presigned URL (computed by API; not persisted). */
    private final URI downloadUrl;

    // ---- Failure diagnostics ---------------------------------------------------

    /** Short machine code of the failure (e.g., SNOWFLAKE_TIMEOUT, S3_ABORTED). */
    private final String errorCode;
    /** Human-friendly message (redacted / non-sensitive). */
    private final String errorDetail;

    // --------------------------------------------------------------------------------

    private ReportJob(Builder b) {
        this.jobId = Objects.requireNonNull(b.jobId, "jobId");
        this.tenantId = Objects.requireNonNull(b.tenantId, "tenantId");
        this.reportType = Objects.requireNonNull(b.reportType, "reportType");
        this.paramsJson = b.paramsJson;
        this.idempotencyKey = b.idempotencyKey;

        this.status = Objects.requireNonNull(b.status, "status");
        this.createdAt = Objects.requireNonNull(b.createdAt, "createdAt");
        this.updatedAt = Objects.requireNonNull(b.updatedAt, "updatedAt");
        this.startedAt = b.startedAt;
        this.finishedAt = b.finishedAt;

        this.s3Key = b.s3Key;
        this.s3Etag = b.s3Etag;
        this.s3SizeBytes = b.s3SizeBytes;
        this.checksumSha256 = b.checksumSha256;
        this.rowsExported = b.rowsExported;
        this.downloadUrl = b.downloadUrl;

        this.errorCode = b.errorCode;
        this.errorDetail = b.errorDetail;
    }

    // ======= Factory methods =====================================================

    /**
     * Create a freshly queued job.
     */
    public static ReportJob queued(String jobId, String tenantId, String reportType, String paramsJson,
            String idempotencyKey, Instant now) {
        return builder()
                .jobId(jobId)
                .tenantId(tenantId)
                .reportType(reportType)
                .paramsJson(paramsJson)
                .idempotencyKey(idempotencyKey)
                .status(ReportStatus.QUEUED)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    // ======= Domain transitions (return NEW instances) ==========================

    /**
     * Transition to RUNNING, setting {@code startedAt} and bumping
     * {@code updatedAt}.
     * Idempotent if already RUNNING.
     */
    public ReportJob markRunning(Instant now) {
        if (status == ReportStatus.RUNNING) {
            return withUpdatedAt(now);
        }
        ensureTransition(ReportStatus.RUNNING);
        return copy(builder()
                .status(ReportStatus.RUNNING)
                .startedAt(now)
                .updatedAt(now));
    }

    /**
     * Transition to COMPLETED with result metadata.
     */
    public ReportJob markCompleted(String s3Key, String s3Etag, Long s3SizeBytes,
            String checksumSha256, Long rowsExported, Instant now) {
        ensureTransition(ReportStatus.COMPLETED);
        return copy(builder()
                .status(ReportStatus.COMPLETED)
                .finishedAt(now)
                .updatedAt(now)
                .s3Key(s3Key)
                .s3Etag(s3Etag)
                .s3SizeBytes(s3SizeBytes)
                .checksumSha256(checksumSha256)
                .rowsExported(rowsExported));
    }

    /**
     * Transition to FAILED with diagnostic information.
     */
    public ReportJob markFailed(String errorCode, String errorDetail, Instant now) {
        ensureTransition(ReportStatus.FAILED);
        return copy(builder()
                .status(ReportStatus.FAILED)
                .finishedAt(now)
                .updatedAt(now)
                .errorCode(errorCode)
                .errorDetail(errorDetail));
    }

    /**
     * Transition to CANCELLED (from QUEUED or RUNNING).
     */
    public ReportJob cancel(Instant now, String reasonCode, String reasonDetail) {
        ensureTransition(ReportStatus.CANCELLED);
        return copy(builder()
                .status(ReportStatus.CANCELLED)
                .finishedAt(now)
                .updatedAt(now)
                .errorCode(reasonCode) // use error fields to carry cancellation reason
                .errorDetail(reasonDetail));
    }

    /**
     * Attach (or refresh) a short-lived presigned URL. This is **not** persisted;
     * used by the API layer when serving GET /v1/reports/{id}.
     */
    public ReportJob withDownloadUrl(URI url) {
        return copy(builder().downloadUrl(url));
    }

    /**
     * Only bump updatedAt (e.g., idempotent RUNNING writes).
     */
    public ReportJob withUpdatedAt(Instant now) {
        return copy(builder().updatedAt(now));
    }

    private void ensureTransition(ReportStatus target) {
        if (!this.status.canTransitionTo(target)) {
            throw new IllegalStateException("Illegal transition: " + status + " -> " + target);
        }
    }

    private ReportJob copy(Builder patch) {
        // Fill the patch with current values where not explicitly set.
        Builder b = toBuilder();
        if (patch.status != null)
            b.status(patch.status);
        if (patch.startedAt != null)
            b.startedAt(patch.startedAt);
        if (patch.finishedAt != null)
            b.finishedAt(patch.finishedAt);
        if (patch.updatedAt != null)
            b.updatedAt(patch.updatedAt);
        if (patch.s3Key != null)
            b.s3Key(patch.s3Key);
        if (patch.s3Etag != null)
            b.s3Etag(patch.s3Etag);
        if (patch.s3SizeBytes != null)
            b.s3SizeBytes(patch.s3SizeBytes);
        if (patch.checksumSha256 != null)
            b.checksumSha256(patch.checksumSha256);
        if (patch.rowsExported != null)
            b.rowsExported(patch.rowsExported);
        if (patch.errorCode != null)
            b.errorCode(patch.errorCode);
        if (patch.errorDetail != null)
            b.errorDetail(patch.errorDetail);
        if (patch.downloadUrl != null)
            b.downloadUrl(patch.downloadUrl);
        return b.build();
    }

    // ======= Getters & simple value helpers =====================================

    public String jobId() {
        return jobId;
    }

    public String tenantId() {
        return tenantId;
    }

    public String reportType() {
        return reportType;
    }

    public String paramsJson() {
        return paramsJson;
    }

    public String idempotencyKey() {
        return idempotencyKey;
    }

    public ReportStatus status() {
        return status;
    }

    /** Value persisted to DB in the VARCHAR status column. */
    public String statusCode() {
        return status.code();
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public Instant startedAt() {
        return startedAt;
    }

    public Instant finishedAt() {
        return finishedAt;
    }

    public String s3Key() {
        return s3Key;
    }

    public String s3Etag() {
        return s3Etag;
    }

    public Long s3SizeBytes() {
        return s3SizeBytes;
    }

    public String checksumSha256() {
        return checksumSha256;
    }

    public Long rowsExported() {
        return rowsExported;
    }

    public URI downloadUrl() {
        return downloadUrl;
    }

    public String errorCode() {
        return errorCode;
    }

    public String errorDetail() {
        return errorDetail;
    }

    /** Convenience flag for downstream logic. */
    public boolean isTerminal() {
        return status.isTerminal();
    }

    // ======= Builder & mapping aids =============================================

    public Builder toBuilder() {
        return builder()
                .jobId(jobId)
                .tenantId(tenantId)
                .reportType(reportType)
                .paramsJson(paramsJson)
                .idempotencyKey(idempotencyKey)
                .status(status)
                .createdAt(createdAt)
                .updatedAt(updatedAt)
                .startedAt(startedAt)
                .finishedAt(finishedAt)
                .s3Key(s3Key)
                .s3Etag(s3Etag)
                .s3SizeBytes(s3SizeBytes)
                .checksumSha256(checksumSha256)
                .rowsExported(rowsExported)
                .downloadUrl(downloadUrl)
                .errorCode(errorCode)
                .errorDetail(errorDetail);
    }

    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for {@link ReportJob}. All time values should be UTC
     * {@link Instant}s.
     * Only the fields not derived from transitions are settable directly.
     */
    public static final class Builder {
        private String jobId;
        private String tenantId;
        private String reportType;
        private String paramsJson;
        private String idempotencyKey;

        private ReportStatus status;
        private Instant createdAt;
        private Instant updatedAt;
        private Instant startedAt;
        private Instant finishedAt;

        private String s3Key;
        private String s3Etag;
        private Long s3SizeBytes;
        private String checksumSha256;
        private Long rowsExported;
        private URI downloadUrl;

        private String errorCode;
        private String errorDetail;

        public Builder jobId(String v) {
            this.jobId = v;
            return this;
        }

        public Builder tenantId(String v) {
            this.tenantId = v;
            return this;
        }

        public Builder reportType(String v) {
            this.reportType = v;
            return this;
        }

        public Builder paramsJson(String v) {
            this.paramsJson = v;
            return this;
        }

        public Builder idempotencyKey(String v) {
            this.idempotencyKey = v;
            return this;
        }

        public Builder status(ReportStatus v) {
            this.status = v;
            return this;
        }

        public Builder createdAt(Instant v) {
            this.createdAt = v;
            return this;
        }

        public Builder updatedAt(Instant v) {
            this.updatedAt = v;
            return this;
        }

        public Builder startedAt(Instant v) {
            this.startedAt = v;
            return this;
        }

        public Builder finishedAt(Instant v) {
            this.finishedAt = v;
            return this;
        }

        public Builder s3Key(String v) {
            this.s3Key = v;
            return this;
        }

        public Builder s3Etag(String v) {
            this.s3Etag = v;
            return this;
        }

        public Builder s3SizeBytes(Long v) {
            this.s3SizeBytes = v;
            return this;
        }

        public Builder checksumSha256(String v) {
            this.checksumSha256 = v;
            return this;
        }

        public Builder rowsExported(Long v) {
            this.rowsExported = v;
            return this;
        }

        public Builder downloadUrl(URI v) {
            this.downloadUrl = v;
            return this;
        }

        public Builder errorCode(String v) {
            this.errorCode = v;
            return this;
        }

        public Builder errorDetail(String v) {
            this.errorDetail = v;
            return this;
        }

        public ReportJob build() {
            return new ReportJob(this);
        }
    }

    // ======= Row mapping helpers (JDBC boundary) =================================

    /**
     * Convert the DB VARCHAR status to {@link ReportStatus}. Use when mapping rows.
     */
    public static ReportStatus mapStatus(String code) {
        return ReportStatus.fromCode(code);
    }

    /**
     * Return the VARCHAR code for this job's status; use in INSERT/UPDATE
     * statements.
     */
    public String toStatusCode() {
        return status.code();
    }
}
