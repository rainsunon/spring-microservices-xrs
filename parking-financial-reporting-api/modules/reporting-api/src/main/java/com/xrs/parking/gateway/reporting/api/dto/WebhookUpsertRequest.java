package com.xrs.parking.gateway.reporting.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request payload for creating/updating a webhook configuration.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WebhookUpsertRequest {

    @NotBlank(message = "Webhook URL is required")
    @Pattern(regexp = "^https?://.*", message = "URL must start with http:// or https://")
    private String url;

    @NotBlank(message = "Secret is required for signature computation")
    private String secret;

    @Builder.Default
    private boolean enabled = true;
}

