package com.xrs.parking.gateway.reporting.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.net.URI;
import java.time.Instant;

/**
 * Read model for report jobs returned by the API.
 *
 * <p>
 * Controller returns this for:
 * <ul>
 * <li>{@code POST /v1/reports} – immediately after queuing (status=QUEUED)</li>
 * <li>{@code GET /v1/reports/{jobId}} – job status polling</li>
 * <li>{@code GET /v1/reports} – listings (subset of fields may be shown)</li>
 * </ul>
 *
 * <p>
 * Notes:
 * <ul>
 * <li>Optional fields (downloadUrl, checksum, etag, rows, sizeBytes) appear
 * only
 * when the job has progressed to a relevant state.</li>
 * <li>Time fields are UTC instants; client can format per locale/timezone.</li>
 * </ul>
 * </p>
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public final class ReportJobResponse {

    /** Stable identifier generated at creation (e.g., ULID). */
    private final String jobId;
    /**
     * Tenant that owns the job; included for support/evidence (not strictly needed
     * for clients).
     */
    private final String tenantId;
    /** Logical report type (e.g., "transactions"). */
    private final String reportType;

    /** Current status: QUEUED, RUNNING, COMPLETED, FAILED, CANCELLED. */
    private final String status;

    /** When the job record was created. */
    private final Instant createdAt;
    /** When the job was last updated (state change). */
    private final Instant updatedAt;

    // ----- Optional result metadata (populated when available) -------------------

    /**
     * Short-lived presigned URL to download the generated file (only on COMPLETED).
     */
    private final URI downloadUrl;
    /** SHA-256 checksum of the file (hex), for integrity verification. */
    private final String checksumSha256;
    /** ETag returned by S3 (may be multipart-specific and not a plain MD5). */
    private final String etag;
    /** Number of rows exported to the file. */
    private final Long rowsExported;
    /**
     * Uncompressed byte size of the payload written; may be null if not tracked.
     */
    private final Long sizeBytes;

    public ReportJobResponse(
            String jobId,
            String tenantId,
            String reportType,
            String status,
            Instant createdAt,
            Instant updatedAt,
            URI downloadUrl,
            String checksumSha256,
            String etag,
            Long rowsExported,
            Long sizeBytes) {
        this.jobId = jobId;
        this.tenantId = tenantId;
        this.reportType = reportType;
        this.status = status;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.downloadUrl = downloadUrl;
        this.checksumSha256 = checksumSha256;
        this.etag = etag;
        this.rowsExported = rowsExported;
        this.sizeBytes = sizeBytes;
    }

    // ---------- Convenience factories for common states -------------------------

    /** Build a minimal response used right after job creation (QUEUED). */
    public static ReportJobResponse queued(String jobId, String tenantId, String reportType, Instant now) {
        return new ReportJobResponse(jobId, tenantId, reportType, "QUEUED", now, now, null, null, null, null, null);
    }

    /** Build a RUNNING response (e.g., after worker pickup). */
    public static ReportJobResponse running(String jobId, String tenantId, String reportType, Instant createdAt,
            Instant now) {
        return new ReportJobResponse(jobId, tenantId, reportType, "RUNNING", createdAt, now, null, null, null, null,
                null);
    }

    /** Build a COMPLETED response including download URL and result metadata. */
    public static ReportJobResponse completed(
            String jobId, String tenantId, String reportType,
            Instant createdAt, Instant now,
            URI downloadUrl, String checksumSha256, String etag,
            Long rowsExported, Long sizeBytes) {
        return new ReportJobResponse(jobId, tenantId, reportType, "COMPLETED", createdAt, now,
                downloadUrl, checksumSha256, etag, rowsExported, sizeBytes);
    }

    /**
     * Build a FAILED response. You may include a human-friendly status in the
     * controller body if needed.
     */
    public static ReportJobResponse failed(String jobId, String tenantId, String reportType, Instant createdAt,
            Instant now) {
        return new ReportJobResponse(jobId, tenantId, reportType, "FAILED", createdAt, now, null, null, null, null,
                null);
    }

    // ---------- Getters ----------------------------------------------------------
    public String getJobId() {
        return jobId;
    }

    public String getTenantId() {
        return tenantId;
    }

    public String getReportType() {
        return reportType;
    }

    public String getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public URI getDownloadUrl() {
        return downloadUrl;
    }

    public String getChecksumSha256() {
        return checksumSha256;
    }

    public String getEtag() {
        return etag;
    }

    public Long getRowsExported() {
        return rowsExported;
    }

    public Long getSizeBytes() {
        return sizeBytes;
    }
}
