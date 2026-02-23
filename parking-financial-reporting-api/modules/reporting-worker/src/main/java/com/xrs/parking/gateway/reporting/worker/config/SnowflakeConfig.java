package com.xrs.parking.gateway.reporting.worker.config;

import javax.sql.DataSource;

import net.snowflake.client.jdbc.SnowflakeBasicDataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Snowflake JDBC configuration (read-only role/warehouse for exporting data).
 *
 * <p>
 * We use {@link SnowflakeBasicDataSource} to leverage connection pooling
 * semantics
 * similar to a DataSource. The worker executes streaming queries (Arrow/JSON)
 * and
 * writes the result to S3 via TransferManager.
 * </p>
 *
 * <p>
 * All values are sourced from <code>application.yml</code> under
 * <code>snowflake.*</code>.
 * </p>
 */
@Configuration
public class SnowflakeConfig {

    @Value("${snowflake.url}")
    private String url;

    @Value("${snowflake.user}")
    private String user;

    @Value("${snowflake.password}")
    private String password;

    @Value("${snowflake.role}")
    private String role;

    @Value("${snowflake.warehouse}")
    private String warehouse;

    @Value("${snowflake.database}")
    private String database;

    @Value("${snowflake.schema}")
    private String schema;

    // Optional driver properties (e.g., ARROW format, keep-alive) from YAML
    @Value("${snowflake.properties.CLIENT_SESSION_KEEP_ALIVE:true}")
    private boolean keepAlive;

    @Value("${snowflake.properties.JDBC_QUERY_RESULT_FORMAT:ARROW}")
    private String queryResultFormat;

    /**
     * A pooled Snowflake DataSource suitable for JdbcTemplate/Batch readers.
     * Marked read-only via session params (role/warehouse/schema should be
     * read-only).
     */
    @Bean(destroyMethod = "close")
    public DataSource snowflakeDataSource() {
        SnowflakeBasicDataSource ds = new SnowflakeBasicDataSource();

        // Build URL with connection parameters
        StringBuilder urlBuilder = new StringBuilder(url);
        if (!url.contains("?")) {
            urlBuilder.append("?");
        } else {
            urlBuilder.append("&");
        }
        urlBuilder.append("CLIENT_SESSION_KEEP_ALIVE=").append(keepAlive);
        urlBuilder.append("&JDBC_QUERY_RESULT_FORMAT=").append(queryResultFormat);
        // Optional performance knobs:
        // urlBuilder.append("&CLIENT_MEMORY_LIMIT=1024"); // MB
        // urlBuilder.append("&CLIENT_RESULT_CHUNK_SIZE=160000"); // rows

        ds.setUrl(urlBuilder.toString());
        ds.setUser(user);
        ds.setPassword(password);
        ds.setRole(role);
        ds.setWarehouse(warehouse);
        ds.setDatabaseName(database);
        ds.setSchema(schema);

        return ds;
    }
}
