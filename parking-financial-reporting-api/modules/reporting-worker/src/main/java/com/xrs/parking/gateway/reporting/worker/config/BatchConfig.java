package com.xrs.parking.gateway.reporting.worker.config;

import javax.sql.DataSource;

import org.springframework.batch.core.configuration.annotation.EnableBatchProcessing;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.repository.support.JobRepositoryFactoryBean;
import org.springframework.batch.support.transaction.ResourcelessTransactionManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskExecutor;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Spring Batch v5 configuration for the worker.
 *
 * <ul>
 * <li>Uses the <b>PostgreSQL</b> DataSource from application.yml for job
 * metadata.</li>
 * <li>Defines a conservative <b>TaskExecutor</b> for parallel
 * steps/readers.</li>
 * <li>Exposes a <b>JobRepository</b> backed by JDBC.</li>
 * </ul>
 *
 * Note: Boot can auto-configure Batch; these beans give you explicit control
 * and testability.
 */
@Configuration
@EnableBatchProcessing
public class BatchConfig {

    /**
     * Transaction manager for Spring Batch (JDBC).
     * Uses the same Postgres DataSource as your reporting job DB.
     */
    @Bean
    public PlatformTransactionManager transactionManager(DataSource dataSource) {
        return new DataSourceTransactionManager(dataSource);
    }

    /**
     * JobRepository backed by the JDBC schema (Spring Batch tables).
     * Spring Boot can initialize the schema if
     * spring.batch.jdbc.initialize-schema=always.
     */
    @Bean
    public JobRepository jobRepository(DataSource dataSource, PlatformTransactionManager txManager) throws Exception {
        JobRepositoryFactoryBean f = new JobRepositoryFactoryBean();
        f.setDataSource(dataSource);
        f.setTransactionManager(txManager);
        f.setIsolationLevelForCreate("ISOLATION_READ_COMMITTED");
        f.setTablePrefix(""); // use defaults; customize if schema-qualified
        f.afterPropertiesSet();
        return f.getObject();
    }

    /**
     * Thread pool for parallel readers/writers within steps.
     * Tune core/max according to instance CPU and target throughput.
     */
    @Bean
    public TaskExecutor batchTaskExecutor() {
        ThreadPoolTaskExecutor exec = new ThreadPoolTaskExecutor();
        exec.setThreadNamePrefix("batch-");
        exec.setCorePoolSize(Math.max(2, Runtime.getRuntime().availableProcessors() / 2));
        exec.setMaxPoolSize(Math.max(4, Runtime.getRuntime().availableProcessors()));
        exec.setQueueCapacity(200);
        exec.setAwaitTerminationSeconds(30);
        exec.initialize();
        return exec;
    }

    /**
     * A resourceless TM can be useful for lightweight tasklets that do not touch
     * DB,
     * but keep the JDBC TM as the default for chunk steps.
     */
    @Bean
    public ResourcelessTransactionManager resourcelessTransactionManager() {
        return new ResourcelessTransactionManager();
    }
}
