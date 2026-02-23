package com.xrs.parking.gateway.reporting.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response DTO for webhook configuration (read/upsert).
 * Redacts the secret by default unless explicitly requested.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WebhookView {

    private String url;

    /**
     * Secret is typically redacted (set to null/empty) in API responses for security.
     */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String secret;

    private boolean enabled;

    /**
     * Indicates whether this is a newly created webhook (true) or an existing one
     * (false).
     */
    @Builder.Default
    private boolean created = false;

    public boolean isCreated() {
        return created;
    }

    /**
     * Nested response for test results.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TestResult {

        @JsonProperty("success")
        private boolean success;

        @JsonProperty("statusCode")
        private Integer statusCode;

        @JsonProperty("message")
        private String message;

        @JsonProperty("responseBody")
        private String responseBody;

        @JsonProperty("error")
        private String error;
    }
}

