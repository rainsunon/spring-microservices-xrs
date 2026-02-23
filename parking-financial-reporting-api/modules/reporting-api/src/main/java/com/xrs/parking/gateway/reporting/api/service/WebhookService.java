package com.xrs.parking.gateway.reporting.api.service;

import com.xrs.parking.gateway.reporting.api.dto.WebhookTestRequest;
import com.xrs.parking.gateway.reporting.api.dto.WebhookUpsertRequest;
import com.xrs.parking.gateway.reporting.api.dto.WebhookView;
import com.xrs.parking.gateway.reporting.api.repository.WebhookRepository;
import com.xrs.parking.gateway.reporting.api.util.HashingUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.util.Optional;

/**
 * Service for webhook management (CRUD + test).
 * Responsibilities:
 * - Store/retrieve webhook configurations per tenant
 * - Compute HMAC-SHA256 signatures for outbound requests
 * - Send test pings to verify reachability
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WebhookService {

    private final WebhookRepository webhookRepository;
    private final RestTemplate restTemplate;

    /**
     * Upsert a webhook for the tenant. Always creates if not exists, updates if
     * exists.
     */
    public WebhookView upsert(String tenantId, WebhookUpsertRequest request) {
        boolean isNew = webhookRepository.findByTenant(tenantId).isEmpty();
        webhookRepository.upsert(tenantId, request.getUrl(), request.getSecret(), request.isEnabled(),
                Instant.now());
        return WebhookView.builder().url(request.getUrl()).secret(null) // Redact
                .enabled(request.isEnabled()).created(isNew).build();
    }

    /**
     * Get the webhook configuration for the tenant (redacted).
     */
    public WebhookView get(String tenantId) {
        WebhookRepository.WebhookRow row = webhookRepository.findByTenant(tenantId)
                .orElseThrow(() -> new IllegalArgumentException("Webhook not found for tenant: " + tenantId));
        return WebhookView.builder().url(row.url).secret(null) // Redact
                .enabled(row.active).created(false).build();
    }

    /**
     * Send a test event to the webhook endpoint.
     */
    public WebhookView.TestResult test(String tenantId, Optional<WebhookTestRequest> optionalRequest) {
        WebhookRepository.WebhookRow row = webhookRepository.findByTenant(tenantId)
                .orElseThrow(() -> new IllegalArgumentException("Webhook not found for tenant: " + tenantId));

        if (!row.active) {
            return WebhookView.TestResult.builder().success(false).message("Webhook is disabled").build();
        }

        String targetUrl = optionalRequest.filter(req -> req.getOverrideUrl() != null)
                .map(WebhookTestRequest::getOverrideUrl).orElse(row.url);

        try {
            return sendTestRequest(targetUrl, row.tenantId, row.secret);
        } catch (Exception e) {
            log.error("Webhook test failed for tenant {}: {}", tenantId, e.getMessage(), e);
            return WebhookView.TestResult.builder().success(false).error(e.getMessage()).build();
        }
    }

    /**
     * Send a signed test event and capture the response.
     */
    private WebhookView.TestResult sendTestRequest(String url, String tenantId, String secret) {
        String nonce = System.nanoTime() + "";
        String payload = String.format(
                "{\"type\":\"webhook.test\",\"tenantId\":\"%s\",\"sentAt\":%d,\"nonce\":\"%s\"}", tenantId,
                System.currentTimeMillis(), nonce);

        String signature = computeHmacSha256(payload, secret);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Signature", signature);
        headers.set("X-Tenant-Id", tenantId);

        HttpEntity<String> entity = new HttpEntity<>(payload, headers);

        try {
            var response = restTemplate.postForEntity(url, entity, String.class);
            return WebhookView.TestResult.builder().success(response.getStatusCode().is2xxSuccessful())
                    .statusCode(response.getStatusCode().value()).message("Webhook test completed")
                    .responseBody(response.getBody()).build();
        } catch (RestClientException e) {
            return WebhookView.TestResult.builder().success(false).message("Failed to send webhook test")
                    .error(e.getMessage()).build();
        }
    }

    /**
     * Compute HMAC-SHA256 signature for the payload.
     */
    private String computeHmacSha256(String payload, String secret) {
        return HashingUtils.hmacSha256Hex(secret, payload);
    }
}

