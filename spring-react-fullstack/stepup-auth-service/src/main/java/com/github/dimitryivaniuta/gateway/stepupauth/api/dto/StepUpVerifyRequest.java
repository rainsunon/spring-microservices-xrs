package com.github.xrs.gateway.stepupauth.api.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * OTP verify request.
 */
public record StepUpVerifyRequest(@NotBlank String otp) {
}
