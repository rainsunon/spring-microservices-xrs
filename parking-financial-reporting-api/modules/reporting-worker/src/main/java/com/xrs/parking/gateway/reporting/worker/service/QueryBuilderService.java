package com.xrs.parking.gateway.reporting.worker.service;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Constructs parameterized SQL statements for supported report types.
 *
 * <p>
 * The worker uses this service to obtain a safe SQL string with {@code ?}
 * placeholders.
 * Binding is done separately (e.g., with {@code PreparedStatement#setObject}).
 * </p>
 *
 * <p>
 * Out of the box it supports {@code transactions} exports, aligned with your
 * earlier design.
 * </p>
 */
public class QueryBuilderService {

    /**
     * Immutable result that carries the SQL and a short descriptor of bound
     * parameters.
     * For {@code transactions}, the bind order is: {@code from, to}.
     */
    public record Query(String reportType, String sql, List<String> bindOrder) {
    }

    /** Build SQL for a report type (throws for unsupported types). */
    public Query build(String reportType) {
        Objects.requireNonNull(reportType, "reportType");
        return switch (reportType.trim().toLowerCase(Locale.ROOT)) {
            case "transactions" -> buildTransactions();
            default -> throw new IllegalArgumentException("Unsupported report type: " + reportType);
        };
    }

    private Query buildTransactions() {
        // Keep column aliases stable — these become CSV headers
        String sql = """
                SELECT
                  tx_id           AS transaction_id,
                  tenant_id       AS tenant_id,
                  lot_id          AS lot_id,
                  started_at      AS started_at,
                  ended_at        AS ended_at,
                  duration_sec    AS duration_sec,
                  amount          AS amount,
                  currency        AS currency,
                  payment_status  AS payment_status
                FROM analytics.transactions_view
                WHERE started_at >= ? AND started_at < ?
                ORDER BY started_at
                """;
        return new Query("transactions", sql, List.of("from", "to"));
    }
}
