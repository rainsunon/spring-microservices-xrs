package com.xrs.parking.gateway.reporting.worker.job;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xrs.parking.gateway.reporting.worker.util.HashingUtils; // shared utility
import com.xrs.parking.gateway.reporting.worker.job.step.S3MultipartUploader;
import java.io.BufferedOutputStream;
import java.io.BufferedWriter;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.zip.GZIPOutputStream;
import javax.sql.DataSource;

import lombok.extern.slf4j.Slf4j;
import net.snowflake.client.jdbc.SnowflakeResultSet;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersInvalidException;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.StepContribution;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.listener.JobExecutionListenerSupport;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.model.CompletedMultipartUpload;
import software.amazon.awssdk.services.s3.model.ObjectCannedACL;

import static java.nio.file.StandardOpenOption.CREATE;
import static java.nio.file.StandardOpenOption.TRUNCATE_EXISTING;

/**
 * Spring Batch job that exports financial report data from Snowflake to CSV
 * (optionally GZIP),
 * uploads it to S3, and notifies the API/repository about status transitions.
 *
 * <h3>Responsibilities</h3>
 * <ul>
 * <li>Mark job RUNNING at start (via {@link ReportStateClient}).</li>
 * <li>Execute a Snowflake query for the requested window & type.</li>
 * <li>Stream results to a temporary CSV file (header + RFC4180 escaping).</li>
 * <li>Optionally GZIP, then upload to S3 with Transfer Manager (MPU for large
 * files).</li>
 * <li>Compute SHA-256 and row count; mark COMPLETED with metadata on success,
 * FAILED on error.</li>
 * </ul>
 *
 * <h3>Job parameters (all required)</h3>
 *
 * <pre>
 * tenantId      : String
 * jobId         : String
 * type          : String           (e.g., "transactions")
 * from          : ISO-8601 OffsetDateTime
 * to            : ISO-8601 OffsetDateTime
 * format        : CSV
 * compression   : NONE | GZIP
 * </pre>
 *
 * <p>
 * <b>Note:</b> This class defines both the {@code exportJob} and its
 * single-step flow.
 * Chunking is intentionally avoided for predictable I/O streaming.
 * </p>
 */
@Slf4j
@Configuration
public class ReportExportJob {

    // --------------------------- Beans
    // ----------------------------------------------------

    @Bean(name = "exportJob")
    public Job exportJob(JobRepository jobRepository,
            @Qualifier("exportStep") Step exportStep) {
        return new JobBuilder("report-export", jobRepository)
                .listener(new StateListener()) // logs + sanity
                .start(exportStep)
                .build();
    }

    @Bean(name = "exportStep")
    public Step exportStep(JobRepository jobRepository,
            PlatformTransactionManager txManager,
            ExportTasklet tasklet) {
        // Tasklet runs in a single transaction boundary (or none); we keep it simple.
        return new StepBuilder("export-step", jobRepository)
                .tasklet(tasklet, txManager)
                .build();
    }

    /**
     * The tasklet that performs the actual export.
     * Step-scoped to receive late-bound JobParameters.
     */
    @Bean
    @StepScope
    public ExportTasklet tasklet(DataSource snowflakeDataSource,
            S3AsyncClient s3AsyncClient,
            ReportStateClient stateClient,
            ObjectMapper objectMapper,
            @Value("${aws.s3.bucket}") String bucket,
            @Value("${export.basePrefix:reports}") String basePrefix,
            @Value("#{jobParameters['tenantId']}") String tenantId,
            @Value("#{jobParameters['jobId']}") String jobId,
            @Value("#{jobParameters['type']}") String type,
            @Value("#{jobParameters['from']}") String fromIso,
            @Value("#{jobParameters['to']}") String toIso,
            @Value("#{jobParameters['format']}") String format,
            @Value("#{jobParameters['compression']}") String compression) {
        return new ExportTasklet(
                snowflakeDataSource, s3AsyncClient, stateClient, objectMapper,
                bucket, basePrefix,
                tenantId, jobId, type, fromIso, toIso, format, compression);
    }

    // --------------------------- Tasklet
    // --------------------------------------------------

    /**
     * Performs a single export from Snowflake to S3 for one job.
     */
    @Slf4j
    public static final class ExportTasklet implements Tasklet {

        private static final DateTimeFormatter DATE_DIR = DateTimeFormatter.ofPattern("yyyy/MM/dd")
                .withZone(ZoneOffset.UTC);

        private final DataSource snowflake;
        private final S3AsyncClient s3;
        private final ReportStateClient state;
        private final ObjectMapper om;

        private final String bucket;
        private final String basePrefix;

        private final String tenantId;
        private final String jobId;
        private final String type;
        private final OffsetDateTime from;
        private final OffsetDateTime to;
        private final String format; // CSV (extensible)
        private final String compression; // NONE | GZIP

        public ExportTasklet(DataSource snowflake,
                S3AsyncClient s3,
                ReportStateClient state,
                ObjectMapper om,
                String bucket,
                String basePrefix,
                String tenantId,
                String jobId,
                String type,
                String fromIso,
                String toIso,
                String format,
                String compression) {
            this.snowflake = Objects.requireNonNull(snowflake);
            this.s3 = Objects.requireNonNull(s3);
            this.state = Objects.requireNonNull(state);
            this.om = Objects.requireNonNull(om);
            this.bucket = Objects.requireNonNull(bucket);
            this.basePrefix = (basePrefix == null || basePrefix.isBlank()) ? "reports" : basePrefix;
            this.tenantId = req("tenantId", tenantId);
            this.jobId = req("jobId", jobId);
            this.type = req("type", type);
            this.from = parseDate(req("from", fromIso));
            this.to = parseDate(req("to", toIso));
            if (!from.isBefore(to)) {
                throw new IllegalArgumentException("'from' must be before 'to'");
            }
            this.format = req("format", format);
            this.compression = req("compression", compression).toUpperCase(Locale.ROOT);
        }

        @Override
        public org.springframework.batch.repeat.RepeatStatus execute(StepContribution contribution,
                ChunkContext chunkContext) {
            final Instant now = Instant.now();
            state.markRunning(tenantId, jobId, now);

            Path tmp = null;
            try (Connection con = snowflake.getConnection()) {

                // 1) Build query for the requested type/window
                final String sql = buildSql(type);
                log.info("Export SQL ({}): {}", type, sql);

                // 2) Stream Snowflake result set to temp CSV
                tmp = Files.createTempFile("report-" + jobId + "-", compression.equals("GZIP") ? ".csv.gz" : ".csv");
                long rows = writeCsv(con, sql, tmp, compression.equals("GZIP"));

                // 3) Compute checksum & size
                String sha256;
                long size;
                try (FileInputStream in = new FileInputStream(tmp.toFile())) {
                    sha256 = HashingUtils.sha256Hex(in);
                }
                size = Files.size(tmp);

                // 4) Upload to S3
                final String key = buildS3Key();
                uploadToS3(tmp, key);

                // 5) COMPLETE
                state.markCompleted(tenantId, jobId, Instant.now(), key, /* etag */ null, size, sha256, rows);
                log.info("Export COMPLETED: tenant={}, jobId={}, key={}, rows={}, sizeBytes={}", tenantId, jobId, key,
                        rows, size);
                return org.springframework.batch.repeat.RepeatStatus.FINISHED;

            } catch (Exception e) {
                log.error("Export FAILED: tenant={}, jobId={}, err={}", tenantId, jobId, e.getMessage(), e);
                state.markFailed(tenantId, jobId, Instant.now(), "EXPORT_ERROR", abbreviate(e.getMessage(), 1000));
                throw new RuntimeException(e);
            } finally {
                // Best-effort cleanup
                if (tmp != null) {
                    try {
                        Files.deleteIfExists(tmp);
                    } catch (Exception ignored) {
                    }
                }
            }
        }

        // ---------------- Helpers ----------------

        private static String req(String name, String v) {
            if (v == null || v.isBlank())
                throw new IllegalArgumentException(name + " is required");
            return v;
        }

        private static OffsetDateTime parseDate(String iso) {
            return OffsetDateTime.parse(iso);
        }

        /**
         * Build a canonical S3 key: basePrefix/tenant/type/yyyy/MM/dd/<jobId>.csv[.gz]
         */
        private String buildS3Key() {
            String datePath = DATE_DIR.format(from.toInstant());
            String ext = compression.equals("GZIP") ? "csv.gz" : "csv";
            return "%s/%s/%s/%s/%s.%s".formatted(
                    basePrefix, tenantId, type, datePath, jobId, ext);
        }

        private void uploadToS3(Path file, String key) {
            try {
                var uploader = new S3MultipartUploader(s3);
                var opts = S3MultipartUploader.Options.builder()
                        .bucketOwnerFullControl(true)
                        .tags(Map.of("tenantId", tenantId, "jobId", jobId))
                        .build();
                uploader.uploadFile(file, bucket, key, opts);
            } catch (Exception e) {
                log.error("Failed to upload {} to s3://{}/{}", file, bucket, key, e);
                throw new RuntimeException("S3 upload failed: " + e.getMessage(), e);
            }
        }

        /**
         * Write CSV with header and RFC4180 escaping. Returns rows written (excluding
         * header).
         * If gzip==true, wraps the output in a {@link GZIPOutputStream}.
         */
        private long writeCsv(Connection con, String sql, Path target, boolean gzip) throws Exception {
            long rows = 0;
            try (var ps = con.prepareStatement(sql)) {
                ps.setObject(1, from.toInstant()); // :from
                ps.setObject(2, to.toInstant()); // :to
                try (ResultSet rs = ps.executeQuery();
                        OutputStream raw = Files.newOutputStream(target, CREATE, TRUNCATE_EXISTING);
                        OutputStream maybeGzip = gzip ? new GZIPOutputStream(new BufferedOutputStream(raw), 1 << 16)
                                : raw;
                        BufferedWriter w = new BufferedWriter(new OutputStreamWriter(maybeGzip, StandardCharsets.UTF_8),
                                1 << 16)) {

                    ResultSetMetaData md = rs.getMetaData();
                    int cols = md.getColumnCount();

                    // Header
                    for (int i = 1; i <= cols; i++) {
                        if (i > 1)
                            w.write(',');
                        w.write(escapeCsv(md.getColumnLabel(i)));
                    }
                    w.write('\n');

                    // Rows
                    while (rs.next()) {
                        for (int i = 1; i <= cols; i++) {
                            if (i > 1)
                                w.write(',');
                            Object v = rs.getObject(i);
                            w.write(escapeCsv(v == null ? "" : toStringCsv(v)));
                        }
                        w.write('\n');
                        rows++;
                    }
                }
            }
            return rows;
        }

        private static String escapeCsv(String v) {
            boolean needQuotes = v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r");
            if (!needQuotes)
                return v;
            String q = v.replace("\"", "\"\"");
            return "\"" + q + "\"";
        }

        private static String toStringCsv(Object v) {
            if (v instanceof java.sql.Timestamp ts) {
                return ts.toInstant().toString();
            }
            if (v instanceof java.sql.Date d) {
                return d.toLocalDate().toString();
            }
            if (v instanceof java.sql.Time t) {
                return t.toLocalTime().toString();
            }
            return String.valueOf(v);
        }

        private static String abbreviate(String s, int max) {
            if (s == null)
                return null;
            return s.length() <= max ? s : s.substring(0, max);
        }

        /**
         * Build a parametrized SQL for the report type.
         * This example targets a canonical Snowflake view; replace with your actual
         * model.
         * Parameters:
         * 1: from (TIMESTAMP_LTZ), 2: to (TIMESTAMP_LTZ)
         */
        private String buildSql(String type) throws JobParametersInvalidException {
            return switch (type) {
                case "transactions" -> """
                        SELECT
                          tx_id         AS transaction_id,
                          tenant_id     AS tenant_id,
                          lot_id        AS lot_id,
                          started_at    AS started_at,
                          ended_at      AS ended_at,
                          duration_sec  AS duration_sec,
                          amount        AS amount,
                          currency      AS currency,
                          payment_status AS payment_status
                        FROM analytics.transactions_view
                        WHERE started_at >= ? AND started_at < ?
                        ORDER BY started_at
                        """;
                default -> throw new JobParametersInvalidException("Unsupported report type: " + type);
            };
        }
    }

    // --------------------------- Listener
    // -----------------------------------------------

    /**
     * Simple listener for extra logging guards and future hooks.
     */
    private static final class StateListener extends JobExecutionListenerSupport {
        @Override
        public void beforeJob(JobExecution jobExecution) {
            JobParameters p = jobExecution.getJobParameters();
            log.info("exportJob START: tenantId={}, jobId={}, type={}, window=[{}..{}], compression={}",
                    p.getString("tenantId"), p.getString("jobId"), p.getString("type"),
                    p.getString("from"), p.getString("to"), p.getString("compression"));
        }

        @Override
        public void afterJob(JobExecution jobExecution) {
            log.info("exportJob END: status={}", jobExecution.getStatus());
        }
    }

    // --------------------------- Collaborator
    // -------------------------------------------

    /**
     * Abstraction the worker uses to update job state in the system of record.
     * Provide one of the following implementations in the worker module:
     * <ul>
     * <li>JDBC to the reporting job database (recommended for robustness)</li>
     * <li>HTTP client to the Reporting API (if DB access is not allowed)</li>
     * </ul>
     */
    public interface ReportStateClient {
        /** Mark job RUNNING (idempotent). */
        void markRunning(String tenantId, String jobId, Instant now);

        /** Mark job COMPLETED with S3 metadata. */
        void markCompleted(String tenantId, String jobId, Instant now,
                String s3Key, String etag, long sizeBytes, String checksumSha256, long rows);

        /** Mark job FAILED with diagnostic code/detail. */
        void markFailed(String tenantId, String jobId, Instant now, String errorCode, String errorDetail);
    }
}
