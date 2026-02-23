package com.xrs.parking.gateway.reporting.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Optional request payload for testing the webhook endpoint.
 * If not provided, uses the stored webhook URL.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WebhookTestRequest {

    /**
     * Optional override URL for dry-run testing.
     * If not provided, uses the stored webhook URL from configuration.
     */
    private String overrideUrl;
}

