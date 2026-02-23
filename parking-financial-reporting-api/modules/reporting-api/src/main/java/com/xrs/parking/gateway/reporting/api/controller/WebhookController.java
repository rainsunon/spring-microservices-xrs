package com.xrs.parking.gateway.reporting.api.controller;

import com.xrs.parking.gateway.reporting.api.config.SecurityConfig;
import com.xrs.parking.gateway.reporting.api.dto.WebhookTestRequest;
import com.xrs.parking.gateway.reporting.api.dto.WebhookUpsertRequest;
import com.xrs.parking.gateway.reporting.api.dto.WebhookView;
import com.xrs.parking.gateway.reporting.api.service.WebhookService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.util.StringUtils;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.*;

/**
 * Webhook management for operators (per-tenant).
 *
 * <p>
 * Responsibilities:
 * </p>
 * <ul>
 * <li>Create/Update the completion webhook (URL + secret +
 * enable/disable).</li>
 * <li>Fetch current webhook configuration.</li>
 * <li>Trigger a signed test ping to verify reachability and signature
 * handling.</li>
 * </ul>
 *
 * <p>
 * Security:
 * </p>
 * <ul>
 * <li>Write requires <b>reports:write</b>; read/test require
 * <b>reports:read</b>.</li>
 * <li>All operations are tenant-scoped (JWT or X-Tenant-Id header).</li>
 * </ul>
 */
@RestController
@RequestMapping("/v1/webhooks")
@RequiredArgsConstructor
public class WebhookController {

    private final WebhookService webhookService;

    /**
     * Create or update the tenant's webhook configuration.
     * <p>
     * Idempotent by (tenant); POST is used as an upsert for simplicity.
     * </p>
     */
    @PostMapping
    public ResponseEntity<WebhookView> upsert(
            @Valid @RequestBody WebhookUpsertRequest request,
            HttpServletRequest httpReq) {

        final String tenantId = resolveTenantOrFail(httpReq);
        WebhookView saved = webhookService.upsert(tenantId, request);

        // For REST clarity we return 201 on first create, 200 on update; the service
        // can flag which occurred.
        URI self = URI.create("/v1/webhooks");
        return saved.isCreated() ? ResponseEntity.created(self).body(saved)
                : ResponseEntity.ok(saved);
    }

    /**
     * Retrieve current webhook configuration for the tenant (redacts secret by
     * default).
     */
    @GetMapping
    public ResponseEntity<WebhookView> get(HttpServletRequest httpReq) {
        final String tenantId = resolveTenantOrFail(httpReq);
        WebhookView view = webhookService.get(tenantId);
        return ResponseEntity.ok(view);
    }

    /**
     * Send a signed test event to the configured URL (or to an override URL for dry
     * runs).
     *
     * <p>
     * The service should:
     * <ul>
     * <li>Construct a small JSON payload (e.g., type="webhook.test", sentAt,
     * nonce).</li>
     * <li>Compute HMAC (e.g., SHA-256) using the stored secret.</li>
     * <li>POST to the URL with headers (X-Signature, X-Tenant-Id, Content-Type:
     * application/json).</li>
     * <li>Capture response status/body for diagnostics.</li>
     * </ul>
     */
    @PostMapping("/test")
    public ResponseEntity<WebhookView.TestResult> test(
            @Valid @RequestBody(required = false) WebhookTestRequest request,
            HttpServletRequest httpReq) {

        final String tenantId = resolveTenantOrFail(httpReq);
        WebhookView.TestResult result = webhookService.test(tenantId, Optional.ofNullable(request));
        return ResponseEntity.ok(result);
    }

    // ===== Helpers ===============================================================

    private String resolveTenantOrFail(HttpServletRequest req) {
        // 1) Try JWT
        var ctx = SecurityContextHolder.getContext();
        if (ctx != null) {
            Authentication auth = ctx.getAuthentication();
            if (auth != null && auth.getPrincipal() instanceof Jwt jwt) {
                var tenant = SecurityConfig.resolveTenant(jwt);
                if (tenant.isPresent())
                    return tenant.get();
            }
        }
        // 2) Fallback header
        String header = req.getHeader("X-Tenant-Id");
        if (StringUtils.hasText(header))
            return header.trim();

        var pd = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        pd.setTitle("Missing tenant");
        pd.setDetail("Tenant could not be resolved from JWT or X-Tenant-Id header.");
        throw new ErrorResponseException(HttpStatus.BAD_REQUEST, pd, null);
    }
}
