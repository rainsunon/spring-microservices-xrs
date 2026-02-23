package com.github.xrs.gateway.stepupauth.api.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Login request.
 */
public record LoginRequest(
        @NotBlank String username, @NotBlank String password) {
}
