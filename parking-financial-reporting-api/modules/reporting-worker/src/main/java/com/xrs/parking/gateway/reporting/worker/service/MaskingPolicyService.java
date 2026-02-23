package com.xrs.parking.gateway.reporting.worker.service;

import com.xrs.parking.gateway.reporting.worker.util.HashingUtils;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Applies column-level masking for PII/sensitive fields before CSV emission.
 *
 * <p>
 * Policies are configured via application properties for simplicity (can be
 * extended to DB table):
 * </p>
 *
 * <pre>
 * masking.columns.email=EMAIL_PARTIAL
 * masking.columns.phone=PHONE_PARTIAL
 * masking.columns.card_pan=LAST4_ONLY
 * masking.columns.customer_id=SHA256
 * masking.default=NONE
 * </pre>
 *
 * <p>
 * Supported strategies:
 * </p>
 * <ul>
 * <li>NONE – emit original value</li>
 * <li>NULLIFY – emit empty string</li>
 * <li>EMAIL_PARTIAL – keep local first char + '@' + domain TLD, mask the
 * rest</li>
 * <li>PHONE_PARTIAL – keep last 4 digits, mask the rest</li>
 * <li>LAST4_ONLY – keep last 4 chars, mask prefix</li>
 * <li>SHA256 – deterministic one-way hash (lowercase hex)</li>
 * </ul>
 */
@Service
public class MaskingPolicyService {

    private final Map<String, String> columnPolicies; // lower-cased columnName -> strategy
    private final Strategy defaultStrategy;

    public MaskingPolicyService(
            @Value("#{${masking.columns:{}}}") Map<String, String> columnPolicies,
            @Value("${masking.default:NONE}") String defaultStrategy) {
        // normalize keys to lowercase for case-insensitive ResultSet column labels
        this.columnPolicies = columnPolicies.entrySet().stream()
                .collect(java.util.stream.Collectors.toMap(
                        e -> e.getKey().toLowerCase(Locale.ROOT),
                        Map.Entry::getValue));
        this.defaultStrategy = Strategy.parse(defaultStrategy);
    }

    /** Strategy enumeration + parser. */
    public enum Strategy {
        NONE, NULLIFY, EMAIL_PARTIAL, PHONE_PARTIAL, LAST4_ONLY, SHA256;

        public static Strategy parse(String s) {
            if (s == null)
                return NONE;
            return Strategy.valueOf(s.trim().toUpperCase(Locale.ROOT));
        }
    }

    /** Decide strategy for a given column label. */
    public Strategy strategyFor(String columnLabel) {
        String key = columnLabel == null ? "" : columnLabel.toLowerCase(Locale.ROOT);
        return Strategy.parse(columnPolicies.getOrDefault(key, defaultStrategy.name()));
    }

    /**
     * Apply masking strategy to a single value.
     *
     * @param columnLabel JDBC column label (for lookup)
     * @param raw         original value (may be null)
     * @return masked string (never null; empty string for NULLIFY/nulls)
     */
    public String mask(String columnLabel, Object raw) {
        Strategy s = strategyFor(columnLabel);
        if (raw == null)
            return s == Strategy.NONE ? "" : apply(s, "");
        String v = String.valueOf(raw);
        return apply(s, v);
    }

    // -------------- impl -------------

    private static String apply(Strategy s, String v) {
        return switch (s) {
            case NONE -> v;
            case NULLIFY -> "";
            case EMAIL_PARTIAL -> maskEmail(v);
            case PHONE_PARTIAL -> maskPhone(v);
            case LAST4_ONLY -> maskLast4(v);
            case SHA256 -> HashingUtils.sha256Hex(v);
        };
    }

    private static String maskEmail(String v) {
        int at = v.indexOf('@');
        if (at <= 0)
            return "****";
        String local = v.substring(0, at);
        String domain = v.substring(at + 1);
        String localMasked = local.isEmpty() ? "*" : (local.charAt(0) + "****");
        String domainMasked = domain.replaceAll("^[^.]+", "****"); // mask subdomain, keep TLD
        return localMasked + "@" + domainMasked;
        // ex: "john.doe@example.com" -> "j****@****.com"
    }

    private static String maskPhone(String v) {
        String digits = v.replaceAll("\\D", "");
        if (digits.length() <= 4)
            return "****" + digits;
        String tail = digits.substring(digits.length() - 4);
        return "****" + tail;
    }

    private static String maskLast4(String v) {
        if (v.length() <= 4)
            return "****";
        return "*".repeat(Math.max(0, v.length() - 4)) + v.substring(v.length() - 4);
    }
}
