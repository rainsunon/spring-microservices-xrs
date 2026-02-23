package com.github.xrs.dealflow.api.auth.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Login request using username/email + password.
 */
public record LoginRequest(
    @NotBlank String username,
    @NotBlank String password
) {
}
