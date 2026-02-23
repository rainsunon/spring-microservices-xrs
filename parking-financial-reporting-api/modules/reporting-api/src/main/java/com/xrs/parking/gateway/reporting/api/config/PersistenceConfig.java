package com.xrs.parking.gateway.reporting.api.config;

import javax.sql.DataSource;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.web.client.RestTemplate;

/**
 * JDBC persistence wiring for the API service (PostgreSQL job database).
 *
 * <p>
 * Spring Boot will autoconfigure a {@link DataSource} from
 * {@code spring.datasource.*}.
 * We keep explicit beans for clarity and testability (e.g., easy to stub in
 * tests).
 * </p>
 */
@Configuration
public class PersistenceConfig {

    /**
     * If no DataSource bean provided by Boot (rare), build a minimal one.
     * <p>
     * In normal runs Boot supplies HikariCP DataSource from application.yml.
     * </p>
     */
    @Bean
    @ConditionalOnMissingBean
    public DataSource dataSource() {
        return DataSourceBuilder.create().build();
    }

    @Bean
    public PlatformTransactionManager transactionManager(DataSource ds) {
        // For JDBC (not JPA), DataSourceTransactionManager is the appropriate TM.
        return new DataSourceTransactionManager(ds);
    }

    @Bean
    public JdbcTemplate jdbcTemplate(DataSource ds) {
        return new JdbcTemplate(ds);
    }

    @Bean
    public NamedParameterJdbcTemplate namedParameterJdbcTemplate(DataSource ds) {
        return new NamedParameterJdbcTemplate(ds);
    }

    @Bean
    public RestTemplate restTemplate() {
        return new RestTemplate();
    }
}
