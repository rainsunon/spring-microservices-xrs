package com.xrs.parking.gateway.reporting.worker;

import java.time.Instant;
import java.util.Optional;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.Banner;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.info.BuildProperties;
import org.springframework.boot.info.GitProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Reporting Worker application entry point.
 *
 * <p>
 * This service consumes SQS messages, runs Spring Batch export jobs that read
 * from Snowflake,
 * streams CSV (optionally GZIP) to S3 via TransferManager, and updates job
 * status in the DB.
 * It is designed for horizontal scaling—run multiple instances to increase
 * throughput.
 * </p>
 *
 * <h3>Key characteristics</h3>
 * <ul>
 * <li><b>Scheduling enabled</b> – drives the lightweight SQS poller
 * (JobMessageListener).</li>
 * <li><b>Graceful shutdown</b> – Spring registers a shutdown hook; long polls
 * and batch jobs finish cleanly.</li>
 * <li><b>Secure logging</b> – start-up log prints environment essentials
 * without secrets.</li>
 * </ul>
 *
 * <h3>Expected configuration (application.yml)</h3>
 * <ul>
 * <li>aws.region, aws.s3.endpoint (dev), aws.sqs.queueUrl</li>
 * <li>snowflake.url/user/password/role/warehouse/database/schema</li>
 * <li>export.basePrefix, export.bufferSize, presign.ttl-seconds (if
 * applicable)</li>
 * <li>spring.batch.jdbc.initialize-schema=always (for dev) or managed via
 * Flyway</li>
 * </ul>
 */
@Slf4j
@EnableScheduling
@SpringBootApplication
public class AppWorker {

    public static void main(String[] args) {
        SpringApplication app = new SpringApplication(AppWorker.class);
        app.setBannerMode(Banner.Mode.CONSOLE);
        app.setRegisterShutdownHook(true); // allow in-flight polls/jobs to finish
        app.run(args);
    }

    /**
     * On boot, print concise, non-sensitive diagnostics so operators can verify
     * wiring.
     * Also sanity-check critical properties (bucket, queue URL).
     */
    @Bean
    CommandLineRunner bootLog(Environment env,
            Optional<BuildProperties> build,
            Optional<GitProperties> git,
            // Provided by AwsConfig as Optional<String> bean
            @Qualifier("reportingJobsQueueUrl") Optional<String> queueUrl,
            @Qualifier("reportingBucket") Optional<String> reportingBucket) {
        return args -> {
            String appName = build.map(BuildProperties::getName).orElse("reporting-worker");
            String version = build.map(BuildProperties::getVersion).orElse("dev");
            String gitRef = git.map(GitProperties::getShortCommitId).orElse("-");
            String branch = git.map(GitProperties::getBranch).orElse("-");
            String region = env.getProperty("aws.region", "us-east-1");

            log.info("=== {} start === version={} git={} branch={} ts={}",
                    appName, version, gitRef, branch, Instant.now());
            log.info("env.activeProfiles={}", String.join(",", env.getActiveProfiles()));
            log.info("aws.region={}  s3.bucket={}  sqs.queueUrl={}",
                    region,
                    reportingBucket.orElse("<unset>"),
                    maskQueueUrl(queueUrl.orElse("<unset>")));
            log.info("snowflake.url={}  warehouse={}  database={}  schema={}",
                    maskJdbcUrl(env.getProperty("snowflake.url")),
                    env.getProperty("snowflake.warehouse", "<unset>"),
                    env.getProperty("snowflake.database", "<unset>"),
                    env.getProperty("snowflake.schema", "<unset>"));

            // Basic sanity checks to fail fast in misconfigured environments
            if (queueUrl.isEmpty() || queueUrl.get().isBlank()) {
                log.warn("SQS queue URL is NOT configured; worker will not consume messages.");
            }
            if (reportingBucket.isEmpty() || reportingBucket.get().isBlank()) {
                log.warn("S3 reporting bucket is NOT configured; uploads will fail.");
            }

            log.info("Startup complete. Waiting for messages…");
        };
    }

    // -------------------- helpers (log masking) --------------------

    /**
     * Mask credentials/host in the queue URL for logs (keep queue name and fifo
     * suffix).
     * Example: https://sqs.us-east-1.amazonaws.com/123456789012/reporting-jobs.fifo
     * -> …/…/…/reporting-jobs.fifo
     */
    private static String maskQueueUrl(String url) {
        if (url == null || url.isBlank())
            return "<unset>";
        int idx = url.lastIndexOf('/');
        return (idx > 0) ? ".../" + url.substring(idx + 1) : url;
    }

    /**
     * Remove credentials and account-specific parts from a JDBC URL for logging.
     * Example: jdbc:snowflake://xy12345.us-east-1.snowflakecomputing.com/?… ->
     * jdbc:snowflake://*.snowflakecomputing.com
     */
    private static String maskJdbcUrl(String jdbcUrl) {
        if (jdbcUrl == null || jdbcUrl.isBlank())
            return "<unset>";
        int hostStart = jdbcUrl.indexOf("jdbc:snowflake://");
        if (hostStart < 0)
            return "jdbc:***";
        int slash = jdbcUrl.indexOf('/', "jdbc:snowflake://".length());
        String hostPart = (slash > 0) ? jdbcUrl.substring(0, slash) : jdbcUrl;
        return hostPart.replaceAll("//[^/]+\\.", "//*."); // redact account prefix
    }
}
