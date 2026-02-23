package com.xrs.parking.gateway.reporting.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Client request to create an asynchronous financial report job.
 *
 * <p>
 * Validations are conservative:
 * <ul>
 * <li>{@code reportType} is required (e.g., "transactions").</li>
 * <li>{@code from} & {@code to} must be present and {@code from &lt; to}.</li>
 * <li>{@code filters} are optional and validated when present.</li>
 * <li>{@code format} currently only supports CSV; {@code compression} defaults
 * to GZIP.</li>
 * </ul>
 * </p>
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public final class ReportCreateRequest {

    /**
     * Logical report type; keep string for forward-compatibility with new types.
     */
    @NotBlank
    @Size(max = 64)
    @Pattern(regexp = "^[a-z][a-z0-9_-]{1,63}$", message = "reportType must be lowercase alphanumerics, dashes or underscores")
    private final String reportType;

    /** Start of the reporting window (inclusive), ISO-8601 with timezone. */
    @NotNull
    private final OffsetDateTime from;

    /** End of the reporting window (exclusive), ISO-8601 with timezone. */
    @NotNull
    private final OffsetDateTime to;

    /** Optional filters (lotIds, paymentStatus ...). */
    @Valid
    private final Filters filters;

    /** Output format; currently CSV only. */
    @NotNull
    private final Format format;

    /** Output compression; defaults to GZIP. */
    @NotNull
    private final Compression compression;

    public ReportCreateRequest(
            String reportType,
            OffsetDateTime from,
            OffsetDateTime to,
            Filters filters,
            Format format,
            Compression compression) {
        this.reportType = reportType;
        this.from = from;
        this.to = to;
        this.filters = filters;
        this.format = format == null ? Format.CSV : format;
        this.compression = compression == null ? Compression.GZIP : compression;
    }

    // ---------- Bean Validation cross-field guard --------------------------------

    /**
     * Ensures {@code from &lt; to}. Bean Validation calls this after field-level
     * checks.
     */
    @AssertTrue(message = "'from' must be before 'to'")
    public boolean isValidWindow() {
        return from != null && to != null && from.isBefore(to);
    }

    // ---------- Getters ----------------------------------------------------------
    public String getReportType() {
        return reportType;
    }

    public OffsetDateTime getFrom() {
        return from;
    }

    public OffsetDateTime getTo() {
        return to;
    }

    public Filters getFilters() {
        return filters;
    }

    public Format getFormat() {
        return format;
    }

    public Compression getCompression() {
        return compression;
    }

    // ---------- Nested DTOs / Enums ---------------------------------------------

    /**
     * Optional filter set. Additional fields can be added without breaking clients.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static final class Filters {

        /**
         * Limit the report to specific parking lots/zones. Kept small to avoid massive
         * IN lists;
         * large selections should be handled by multiple jobs or server-side lookups.
         */
        @Size(max = 100, message = "At most 100 lotIds allowed")
        private final List<@Pattern(regexp = "^[A-Za-z0-9_-]{1,64}$") String> lotIds;

        /**
         * Restrict by payment status (domain strings; server validates allowed values).
         */
        @Size(max = 10, message = "At most 10 paymentStatus values allowed")
        private final List<@Pattern(regexp = "^[A-Z_]{2,32}$") String> paymentStatus;

        public Filters(List<String> lotIds, List<String> paymentStatus) {
            this.lotIds = lotIds;
            this.paymentStatus = paymentStatus;
        }

        public List<String> getLotIds() {
            return lotIds;
        }

        public List<String> getPaymentStatus() {
            return paymentStatus;
        }
    }

    /** Output format for generated files (extensible). */
    public enum Format {
        /** Comma-separated values with a header row (RFC 4180). */
        CSV
    }

    /** Compression algorithm for the generated file. */
    public enum Compression {
        /** Store uncompressed CSV (large files, higher egress). */
        NONE,
        /** GZIP-compressed CSV (recommended; default). */
        GZIP
    }
}
