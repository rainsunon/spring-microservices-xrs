package com.xrs.parking.gateway.reporting.api.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;

import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;

/**
 * Service for handling idempotency keys in report job creation.
 *
 * <p>
 * Idempotency ensures that clients can safely retry requests without creating
 * duplicate jobs.
 * The service validates and sanitizes idempotency keys provided by clients via
 * the
 * {@code Idempotency-Key} header.
 * </p>
 *
 * <p>
 * Key features:
 * </p>
 * <ul>
 * <li>Validates key format (length, characters)</li>
 * <li>Sanitizes keys to prevent injection attacks</li>
 * <li>Supports optional keys (not required for operation)</li>
 * </ul>
 */
@Slf4j
@Service
public class IdempotencyService {

    private static final int MAX_KEY_LENGTH = 128;
    private static final int MIN_KEY_LENGTH = 1;
    private static final HexFormat HEX_FORMAT = HexFormat.of();

    /**
     * Sanitize and validate an idempotency key.
     *
     * @param key the raw idempotency key from the header (may be null or empty)
     * @return Optional containing the sanitized key if valid, empty otherwise
     */
    public Optional<String> sanitize(Optional<String> key) {
        if (key == null || key.isEmpty()) {
            return Optional.empty();
        }

        String trimmed = key.get().trim();

        // Validate length
        if (trimmed.length() < MIN_KEY_LENGTH || trimmed.length() > MAX_KEY_LENGTH) {
            log.warn("Idempotency key rejected due to invalid length: {}", trimmed.length());
            return Optional.empty();
        }

        // Validate characters (allow alphanumeric, dash, underscore, dot)
        if (!trimmed.matches("^[a-zA-Z0-9._\\-]+$")) {
            log.warn("Idempotency key rejected due to invalid characters");
            return Optional.empty();
        }

        return Optional.of(trimmed);
    }

    /**
     * Generate a hash-based idempotency key from request parameters.
     * This can be used when clients don't provide an explicit key.
     *
     * @param tenantId   the tenant identifier
     * @param reportType the report type
     * @param from       the start timestamp
     * @param to         the end timestamp
     * @return a hash-based idempotency key
     */
    public String generateKey(String tenantId, String reportType, String from, String to) {
        String input = String.format("%s:%s:%s:%s", tenantId, reportType, from, to);
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
            return HEX_FORMAT.formatHex(hash).substring(0, 32); // Use first 32 hex chars
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 is guaranteed to be available in Java
            throw new RuntimeException("SHA-256 algorithm not available", e);
        }
    }
}
