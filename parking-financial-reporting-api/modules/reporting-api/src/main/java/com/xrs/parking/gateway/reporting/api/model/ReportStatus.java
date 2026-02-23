package com.xrs.parking.gateway.reporting.api.model;

import java.util.EnumSet;
import java.util.Set;

/**
 * In-memory status model for report jobs.
 *
 * <p>
 * <b>Important:</b> The database stores status as VARCHAR, not as a DB enum.
 * We keep the string codes stable via {@link #code()} and convert at the
 * boundaries.
 * </p>
 *
 * <p>
 * Allowed transitions (enforced by {@link #canTransitionTo(ReportStatus)}):
 * </p>
 * 
 * <pre>
 *   QUEUED  -> RUNNING | CANCELLED
 *   RUNNING -> COMPLETED | FAILED | CANCELLED
 *   COMPLETED, FAILED, CANCELLED -> (terminal; no further transitions)
 * </pre>
 */
public enum ReportStatus {

    /** Job accepted but not yet picked by a worker. */
    QUEUED(false),
    /** Worker is exporting data (Snowflake -> S3). */
    RUNNING(false),
    /** Export finished successfully; presigned URL can be issued. */
    COMPLETED(true),
    /** Export failed; see errorCode/errorDetail for diagnostics. */
    FAILED(true),
    /** Job cancelled by client or system policy. */
    CANCELLED(true);

    private final boolean terminal;

    ReportStatus(boolean terminal) {
        this.terminal = terminal;
    }

    /** @return true if this state is terminal (no further transitions allowed). */
    public boolean isTerminal() {
        return terminal;
    }

    /**
     * Machine-friendly string that is persisted in the DB (VARCHAR).
     * We use enum name as code for simplicity and stability.
     */
    public String code() {
        return name();
    }

    /**
     * Parse a VARCHAR status from DB into the enum (case-insensitive).
     * 
     * @throws IllegalArgumentException for unknown/invalid codes.
     */
    public static ReportStatus fromCode(String code) {
        if (code == null)
            throw new IllegalArgumentException("status code is null");
        return ReportStatus.valueOf(code.trim().toUpperCase());
    }

    /**
     * Validate if a transition from this status to {@code target} is allowed.
     * Used by the domain methods of {@link ReportJob}.
     */
    public boolean canTransitionTo(ReportStatus target) {
        if (target == null)
            return false;
        if (this == target)
            return true; // idempotent write is allowed

        if (this.terminal)
            return false;

        return switch (this) {
            case QUEUED -> allowed(target, RUNNING, CANCELLED);
            case RUNNING -> allowed(target, COMPLETED, FAILED, CANCELLED);
            case COMPLETED, FAILED, CANCELLED -> false; // already covered by terminal guard
        };
    }

    private static boolean allowed(ReportStatus target, ReportStatus... options) {
        Set<ReportStatus> set = EnumSet.noneOf(ReportStatus.class);
        for (ReportStatus o : options)
            set.add(o);
        return set.contains(target);
    }
}
