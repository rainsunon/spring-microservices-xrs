package com.xrs.parking.gateway.reporting.worker.util;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Deterministic splitter for large time windows into smaller sub-windows.
 *
 * <p>
 * Used by the worker to break a big export (e.g., 90 days) into daily/weekly
 * chunks
 * that are easier on Snowflake and allow progressive checkpointing.
 * </p>
 *
 * <h3>Conventions</h3>
 * <ul>
 * <li>Windows are <b>half-open</b>: {@code [start, end)}.</li>
 * <li>All math is done in UTC unless you pass a specific offset.</li>
 * <li>Last partition ends exactly at the requested {@code to}.</li>
 * </ul>
 */
public final class TimeWindowPartitioner {

    private TimeWindowPartitioner() {
    }

    /** Immutable half-open window. */
    public record Window(Instant startInclusive, Instant endExclusive) {
        public Window {
            Objects.requireNonNull(startInclusive, "startInclusive");
            Objects.requireNonNull(endExclusive, "endExclusive");
            if (!startInclusive.isBefore(endExclusive)) {
                throw new IllegalArgumentException("start must be before end");
            }
        }

        /** Length of this window. */
        public Duration duration() {
            return Duration.between(startInclusive, endExclusive);
        }
    }

    /**
     * Partition {@code [from, to)} into fixed-size slices (e.g., 1 day) in UTC.
     *
     * @param from  inclusive start (UTC)
     * @param to    exclusive end (UTC)
     * @param slice max duration per slice (positive)
     */
    public static List<Window> partitionFixed(Instant from, Instant to, Duration slice) {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(slice, "slice");
        if (!from.isBefore(to))
            throw new IllegalArgumentException("'from' must be before 'to'");
        if (slice.isZero() || slice.isNegative())
            throw new IllegalArgumentException("slice must be positive");

        List<Window> parts = new ArrayList<>();
        Instant cur = from;
        while (cur.plus(slice).isBefore(to)) {
            parts.add(new Window(cur, cur.plus(slice)));
            cur = cur.plus(slice);
        }
        parts.add(new Window(cur, to));
        return parts;
    }

    /**
     * Partition {@code [from, to)} by UTC calendar days (midnight boundaries),
     * useful for daily Snowflake partitions and S3 foldering.
     */
    public static List<Window> partitionByUtcDays(OffsetDateTime from, OffsetDateTime to) {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        if (!from.isBefore(to))
            throw new IllegalArgumentException("'from' must be before 'to'");

        OffsetDateTime cur = from.withOffsetSameInstant(ZoneOffset.UTC);
        OffsetDateTime end = to.withOffsetSameInstant(ZoneOffset.UTC);

        List<Window> out = new ArrayList<>();

        // First partial day
        OffsetDateTime firstBoundary = cur.toLocalDate().plusDays(1).atStartOfDay().atOffset(ZoneOffset.UTC);
        if (firstBoundary.isAfter(end)) {
            out.add(new Window(cur.toInstant(), end.toInstant()));
            return out;
        }
        out.add(new Window(cur.toInstant(), firstBoundary.toInstant()));
        cur = firstBoundary;

        // Full days
        while (cur.plusDays(1).isBefore(end) || cur.plusDays(1).isEqual(end)) {
            OffsetDateTime next = cur.plusDays(1);
            if (next.isAfter(end))
                break; // guard
            out.add(new Window(cur.toInstant(), next.toInstant()));
            cur = next;
        }

        // Tail partial day, if any
        if (cur.isBefore(end)) {
            out.add(new Window(cur.toInstant(), end.toInstant()));
        }
        return coalesceSmall(out);
    }

    /**
     * Partition by a maximum number of days per slice without forcing midnight
     * alignment.
     * Example: break 40-day interval into 3 × 14d and a tail.
     */
    public static List<Window> partitionByMaxDays(OffsetDateTime from, OffsetDateTime to, int maxDays) {
        if (maxDays < 1)
            throw new IllegalArgumentException("maxDays must be >= 1");
        return partitionFixed(from.toInstant(), to.toInstant(), Duration.ofDays(maxDays));
    }

    // Merge leading/trailing sub-day windows if they’d create tiny fragments.
    private static List<Window> coalesceSmall(List<Window> in) {
        if (in.size() <= 1)
            return in;
        List<Window> out = new ArrayList<>(in.size());
        Window prev = in.get(0);
        for (int i = 1; i < in.size(); i++) {
            Window cur = in.get(i);
            // If either prev or cur is less than a minute, merge to reduce fragmentation.
            if (prev.duration().compareTo(Duration.ofMinutes(1)) < 0) {
                prev = new Window(prev.startInclusive(), cur.endExclusive());
            } else {
                out.add(prev);
                prev = cur;
            }
        }
        out.add(prev);
        return out;
    }
}
