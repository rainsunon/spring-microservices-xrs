package com.xrs.parking.gateway.reporting.worker.job.step;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Duration;
import java.util.Objects;
import java.util.function.Consumer;

import javax.sql.DataSource;

import lombok.extern.slf4j.Slf4j;

/**
 * Thin, safe Snowflake JDBC helper for streaming analytical queries.
 *
 * <p>
 * Goals:
 * </p>
 * <ul>
 * <li>Open a connection with your {@code SnowflakeBasicDataSource} (configured
 * in {@code SnowflakeConfig}).</li>
 * <li>Prepare a statement, bind parameters, apply sensible fetch & query
 * timeouts.</li>
 * <li>Expose a single callback to process the {@link ResultSet} stream.</li>
 * <li>Always close JDBC resources deterministically.</li>
 * </ul>
 *
 * <p>
 * Usage:
 * </p>
 *
 * <pre>{@code
 * reader.stream(
 *         "SELECT * FROM analytics.transactions_view WHERE started_at >= ? AND started_at < ? ORDER BY started_at",
 *         stmt -> {
 *             stmt.setObject(1, from.toInstant());
 *             stmt.setObject(2, to.toInstant());
 *         },
 *         rs -> {
 *             // hand ResultSet to CsvWriter
 *             csvWriter.write(rs, out, options, progress);
 *         });
 * }</pre>
 */
@Slf4j
public final class SnowflakeReader {

    private final DataSource dataSource;
    private final int fetchSize;
    private final Duration queryTimeout;

    /**
     * @param dataSource Snowflake {@link javax.sql.DataSource} (pooled) from your
     *                   {@code SnowflakeConfig}.
     * @param fetchSize  JDBC fetch size hint; Snowflake driver uses it as a logical
     *                   chunking control.
     * @param timeout    Per-statement query timeout (server-side), for safety.
     */
    public SnowflakeReader(DataSource dataSource, int fetchSize, Duration timeout) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
        this.fetchSize = Math.max(1, fetchSize);
        this.queryTimeout = Objects.requireNonNull(timeout, "timeout");
    }

    /**
     * Stream a query result set to a consumer, ensuring resources are closed.
     *
     * <p>
     * All work happens on the caller thread. The method blocks until the consumer
     * finishes reading the {@link ResultSet}.
     * </p>
     *
     * @param sql      parameterized SQL
     * @param binder   parameter binder for the prepared statement (may be a
     *                 lambda); called exactly once
     * @param consumer consumer that receives the open {@link ResultSet} and must
     *                 read it fully
     */
    public void stream(String sql, Consumer<PreparedStatement> binder, Consumer<ResultSet> consumer) {
        Objects.requireNonNull(sql, "sql");
        Objects.requireNonNull(binder, "binder");
        Objects.requireNonNull(consumer, "consumer");

        try (Connection con = dataSource.getConnection();
                PreparedStatement ps = con.prepareStatement(sql, ResultSet.TYPE_FORWARD_ONLY,
                        ResultSet.CONCUR_READ_ONLY)) {

            // Snowflake driver honors fetch size for chunking; values 10k–200k are common.
            ps.setFetchSize(fetchSize);

            // Query timeout in seconds (server-side). Protects the worker from runaway
            // queries.
            int seconds = (int) Math.max(1, queryTimeout.getSeconds());
            ps.setQueryTimeout(seconds);

            // Bind parameters before execution
            binder.accept(ps);

            try (ResultSet rs = ps.executeQuery()) {
                consumer.accept(rs);
            }
        } catch (Exception e) {
            // Surface exception; caller (Batch step) decides how to handle (mark failed /
            // retry).
            throw new RuntimeException("Snowflake query failed: " + e.getMessage(), e);
        }
    }
}
