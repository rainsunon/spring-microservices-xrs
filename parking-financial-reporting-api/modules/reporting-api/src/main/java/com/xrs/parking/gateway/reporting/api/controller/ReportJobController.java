package com.xrs.parking.gateway.reporting.api.controller;

import com.xrs.parking.gateway.reporting.api.config.SecurityConfig;
import com.xrs.parking.gateway.reporting.api.dto.ReportCreateRequest;
import com.xrs.parking.gateway.reporting.api.dto.ReportJobResponse;
import com.xrs.parking.gateway.reporting.api.service.ReportJobService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import java.net.URI;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.*;

/**
 * REST controller for the Reporting API job lifecycle.
 *
 * <p>
 * Responsibilities:
 * </p>
 * <ul>
 * <li>Create new report jobs (idempotent via <b>Idempotency-Key</b>
 * header).</li>
 * <li>Expose job status and, when completed, a short-TTL <b>presigned S3
 * URL</b>.</li>
 * <li>List jobs for the current tenant with server-side filtering.</li>
 * </ul>
 *
 * <p>
 * Security:
 * </p>
 * <ul>
 * <li>Requires OAuth2 JWT with scopes:
 * <ul>
 * <li><b>reports:write</b> – POST /v1/reports</li>
 * <li><b>reports:read</b> – GET /v1/reports, /v1/reports/{id}</li>
 * </ul>
 * </li>
 * <li>Tenant isolation by JWT claim (tenant_id/tenant/realm/organization) or
 * fallback header <b>X-Tenant-Id</b>.</li>
 * </ul>
 */
@RestController
@RequestMapping("/v1/reports")
@Validated
@RequiredArgsConstructor
public class ReportJobController {

    private final ReportJobService reportJobService;

    /**
     * Create a new report job. The request is <b>asynchronous</b>; the API returns
     * a job identifier.
     *
     * <p>
     * Idempotency:
     * </p>
     * <ul>
     * <li>Provide <b>Idempotency-Key</b> header to receive the same job on
     * retries.</li>
     * <li>The service stores a short-lived mapping (tenant, type, params hash) →
     * jobId.</li>
     * </ul>
     *
     * @param request validated report parameters (type, time window, filters,
     *                format/compression)
     * @param httpReq for accessing headers (tenant header, idempotency key)
     * @return 202 Accepted with job metadata and Location pointing to the job
     *         status endpoint
     */
    @PostMapping
    public ResponseEntity<ReportJobResponse> createJob(
            @Valid @RequestBody ReportCreateRequest request,
            HttpServletRequest httpReq) {

        final String tenantId = resolveTenantOrFail(httpReq);
        final Optional<String> idemKey = header(httpReq, "Idempotency-Key");

        ReportJobResponse job = reportJobService.createJob(tenantId, request, idemKey);

        // RFC-conformant Location header for the created/queued job
        URI location = URI.create("/v1/reports/" + job.getJobId());
        return ResponseEntity.accepted()
                .location(location)
                .body(job);
    }

    /**
     * Fetch a single job by identifier (tenant-scoped).
     *
     * <p>
     * When the job is COMPLETED, the payload may include a short-lived
     * <b>downloadUrl</b> (presigned S3 GET) together with checksum & size metadata.
     * </p>
     */
    @GetMapping("{jobId}")
    public ResponseEntity<ReportJobResponse> getJob(
            @PathVariable("jobId") @Pattern(regexp = "^[A-Za-z0-9_\\-\\.]{6,128}$", message = "Invalid jobId format") String jobId,
            HttpServletRequest httpReq) {

        final String tenantId = resolveTenantOrFail(httpReq);
        ReportJobResponse job = reportJobService.getJob(tenantId, jobId);
        return ResponseEntity.ok(job);
    }

    /**
     * List jobs for the current tenant with optional filters.
     *
     * <p>
     * For simplicity this returns a list; if you later need large result sets,
     * return a Page and expose pagination metadata headers.
     * </p>
     *
     * @param status optional status filter
     *               (QUEUED/RUNNING/COMPLETED/FAILED/CANCELLED)
     * @param type   optional report type (e.g., "transactions")
     * @param from   optional ISO-8601 (inclusive) creation timestamp filter
     * @param to     optional ISO-8601 (exclusive) creation timestamp filter
     * @param page   0-based page index
     * @param size   page size (1..200)
     */
    @GetMapping
    public ResponseEntity<List<ReportJobResponse>> listJobs(
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "type", required = false) String type,
            @RequestParam(name = "from", required = false) String from,
            @RequestParam(name = "to", required = false) String to,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size,
            HttpServletRequest httpReq) {

        final String tenantId = resolveTenantOrFail(httpReq);

        var result = reportJobService.listJobs(tenantId, status, type, from, to, page, size);

        // Optional: emit pagination hints as headers if your service returns total
        // counts.
        HttpHeaders headers = new HttpHeaders();
        headers.add("X-Page", Integer.toString(page));
        headers.add("X-Size", Integer.toString(size));
        result.total().ifPresent(total -> headers.add("X-Total-Count", total.toString()));

        return new ResponseEntity<>(result.items(), headers, HttpStatus.OK);
    }

    // ===== Helpers ===============================================================

    private static final String TENANT_ID_PATTERN = "^[a-zA-Z0-9._\\-]{1,128}$";

    private Optional<String> header(HttpServletRequest req, String name) {
        String v = req.getHeader(name);
        return StringUtils.hasText(v) ? Optional.of(v.trim()) : Optional.empty();
    }

    /**
     * Resolve tenant from JWT claims first, then fallback to header
     * {@code X-Tenant-Id}.
     * If neither is present, respond with 400 Bad Request.
     */
    private String resolveTenantOrFail(HttpServletRequest req) {
        // 1) Try JWT
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Jwt jwt) {
            var tenant = SecurityConfig.resolveTenant(jwt);
            if (tenant.isPresent()) {
                return tenant.get();
            }
        }
        // 2) Fallback header
        var fromHeader = header(req, "X-Tenant-Id");
        if (fromHeader.isPresent()) {
            String tenantId = fromHeader.get();
            // Validate tenant ID format
            if (!tenantId.matches(TENANT_ID_PATTERN)) {
                var pd = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
                pd.setTitle("Invalid tenant ID");
                pd.setDetail("Tenant ID must be 1-128 alphanumeric characters, dots, dashes, or underscores.");
                throw new ErrorResponseException(HttpStatus.BAD_REQUEST, pd, null);
            }
            return tenantId;
        }

        // 3) Fail fast with RFC 7807 payload
        var pd = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        pd.setTitle("Missing tenant");
        pd.setDetail("Tenant could not be resolved from JWT or X-Tenant-Id header.");
        throw new ErrorResponseException(HttpStatus.BAD_REQUEST, pd, null);
    }
}
