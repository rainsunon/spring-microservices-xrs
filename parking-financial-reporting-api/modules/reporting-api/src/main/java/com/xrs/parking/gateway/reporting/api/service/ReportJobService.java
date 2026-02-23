package com.xrs.parking.gateway.reporting.api.service;

import com.xrs.parking.gateway.reporting.api.dto.ReportCreateRequest;
import com.xrs.parking.gateway.reporting.api.dto.ReportJobResponse;
import com.xrs.parking.gateway.reporting.api.model.ReportJob;
import com.xrs.parking.gateway.reporting.api.model.ReportStatus;
import com.xrs.parking.gateway.reporting.api.repository.ReportJobRepository;
import jakarta.validation.constraints.Min;
import java.net.URI;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

/**
 * Application service for the report job lifecycle (API layer).
 *
 * <p>
 * Responsibilities:
 * </p>
 * <ul>
 * <li>Enforce business constraints (date range limits, tenancy,
 * idempotency).</li>
 * <li>Create jobs, persist <i>QUEUED</i> state, enqueue SQS message for
 * worker.</li>
 * <li>Serve job state with optional presigned URL when completed.</li>
 * <li>List jobs with filters and pagination.</li>
 * </ul>
 */
@Service
public class ReportJobService {

    private final ReportJobRepository jobRepo;
    private final IdempotencyService idempotency;
    private final PresignedUrlService presignedUrlService;
    private final JobEnqueuePublisher jobPublisher; // SQS publisher (see modules/reporting-api/sqs)

    /** Safety cap for date windows; aligned with worker's EXPORT_MAX_RANGE_DAYS. */
    private final int maxRangeDays;

    public ReportJobService(
            ReportJobRepository jobRepo,
            IdempotencyService idempotency,
            PresignedUrlService presignedUrlService,
            JobEnqueuePublisher jobPublisher,
            @Value("${export.maxRangeDays:31}") @Min(1) int maxRangeDays) {
        this.jobRepo = jobRepo;
        this.idempotency = idempotency;
        this.presignedUrlService = presignedUrlService;
        this.jobPublisher = jobPublisher;
        this.maxRangeDays = maxRangeDays < 1 ? 31 : maxRangeDays;
    }

    // -------------------------------------------------------------------------------------
    // API surface used by controllers
    // -------------------------------------------------------------------------------------

    /**
     * Create (or return) a report job. Handles idempotency and enqueues the worker
     * task.
     *
     * @param tenantId       required tenant
     * @param req            validated request payload
     * @param idempotencyKey optional client-provided Idempotency-Key header
     */
    public ReportJobResponse createJob(String tenantId, ReportCreateRequest req, Optional<String> idempotencyKey) {
        Objects.requireNonNull(tenantId, "tenantId");
        Objects.requireNonNull(req, "req");

        // Business guardrails
        enforceWindow(req.getFrom(), req.getTo(), maxRangeDays);

        // Idempotency
        final Optional<String> cleanKey = idempotency.sanitize(idempotencyKey);
        if (cleanKey.isPresent()) {
            var existing = jobRepo.findByIdempotency(tenantId, cleanKey.get());
            if (existing.isPresent()) {
                return toResponse(existing.get(), /* attachPresigned= */true);
            }
        }

        // Create job
        Instant now = Instant.now();
        String jobId = ulidLike(); // Stable 26-char ULID-like or UUID; replace with your preferred generator
        var paramsJson = toParamsJson(req); // stored snapshot for worker

        ReportJob job = ReportJob.queued(jobId, tenantId, req.getReportType(), paramsJson, cleanKey.orElse(null), now);
        jobRepo.insertQueued(job);

        // Enqueue to SQS (fire-and-forget; publisher should have its own
        // retries/backoff)
        jobPublisher.publish(tenantId, jobId, req);

        return toResponse(job, false);
    }

    /**
     * Get a job by id (tenant-scoped). When COMPLETED, includes a presigned URL.
     */
    @Cacheable(cacheNames = "reportJob", key = "#tenantId + ':' + #jobId")
    public ReportJobResponse getJob(String tenantId, String jobId) {
        var job = jobRepo.findByTenantAndJobId(tenantId, jobId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found"));

        return toResponse(job, /* attachPresigned= */true);
    }

    /**
     * List jobs for tenant with optional filters and simple pagination.
     * Returns items and optionally a total count (can be expensive; you can drop
     * the COUNT if not needed).
     */
    public ListResult<ReportJobResponse> listJobs(
            String tenantId,
            String status, String type,
            String fromIso, String toIso,
            int page, int size) {

        Instant from = parseInstantOrNull(fromIso);
        Instant to = parseInstantOrNull(toIso);

        long total = jobRepo.count(tenantId, emptyToNull(status), emptyToNull(type), from, to);
        int offset = Math.max(0, page) * Math.max(1, size);

        List<ReportJobResponse> items = jobRepo
                .list(tenantId, emptyToNull(status), emptyToNull(type), from, to, offset, size)
                .stream()
                .map(j -> toResponse(j, /* attachPresigned= */false)) // do NOT generate URLs in bulk lists
                .toList();

        return new ListResult<>(items, Optional.of(total));
    }

    // -------------------------------------------------------------------------------------
    // Mapping & helpers
    // -------------------------------------------------------------------------------------

    private ReportJobResponse toResponse(ReportJob job, boolean attachPresigned) {
        URI url = null;
        if (attachPresigned && job.status() == ReportStatus.COMPLETED && job.s3Key() != null) {
            url = presignedUrlService.presign(job.s3Key()).orElse(null);
        }
        return new ReportJobResponse(
                job.jobId(),
                job.tenantId(),
                job.reportType(),
                job.statusCode(),
                job.createdAt(),
                job.updatedAt(),
                url,
                job.checksumSha256(),
                job.s3Etag(),
                job.rowsExported(),
                job.s3SizeBytes());
    }

    private static void enforceWindow(OffsetDateTime from, OffsetDateTime to, int maxDays) {
        if (from == null || to == null || !from.isBefore(to)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "'from' must be before 'to'");
        }
        Duration d = Duration.between(from, to);
        if (d.compareTo(Duration.ofDays(maxDays)) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Requested window exceeds " + maxDays + " days");
        }
    }

    private static String emptyToNull(String s) {
        return (s == null || s.isBlank()) ? null : s;
    }

    private static Instant parseInstantOrNull(String iso) {
        if (iso == null || iso.isBlank())
            return null;
        return OffsetDateTime.parse(iso).toInstant();
    }

    private static String toParamsJson(ReportCreateRequest req) {
        // Keep a compact, stable snapshot. You can replace with your ObjectMapper if
        // you prefer.
        return """
                {"type":"%s","from":"%s","to":"%s","format":"%s","compression":"%s"}
                """.formatted(
                req.getReportType(),
                req.getFrom().withOffsetSameInstant(ZoneOffset.UTC),
                req.getTo().withOffsetSameInstant(ZoneOffset.UTC),
                req.getFormat(),
                req.getCompression()).replace("\n", "");
    }

    /**
     * Simple ULID/UUID surrogate; replace with a real ULID generator if you prefer
     * monotonic sortability.
     */
    private static String ulidLike() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    // -------------------------------------------------------------------------------------
    // Small list wrapper used by controllers for pagination headers
    // -------------------------------------------------------------------------------------

    /**
     * List + optional total count. Controllers can emit {@code X-Total-Count} if
     * present.
     */
    public record ListResult<T>(List<T> items, Optional<Long> total) {
    }
}
