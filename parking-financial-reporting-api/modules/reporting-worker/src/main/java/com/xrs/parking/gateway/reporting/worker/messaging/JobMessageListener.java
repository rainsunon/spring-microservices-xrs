package com.xrs.parking.gateway.reporting.worker.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;
import software.amazon.awssdk.services.sqs.model.ChangeMessageVisibilityRequest;
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;

/**
 * Lightweight SQS poller that consumes {@link JobMessage} events and launches
 * the
 * Spring Batch export job.
 *
 * <h3>Design</h3>
 * <ul>
 * <li>Uses {@link SqsAsyncClient} long polling (20s) on a single thread; the
 * Batch job
 * itself performs the heavy lifting (I/O parallelism).</li>
 * <li>Extends message visibility while the Batch job is running to avoid
 * duplicate processing.</li>
 * <li>Deletes the message on successful completion; otherwise lets SQS redrive
 * to DLQ.</li>
 * </ul>
 *
 * <p>
 * To scale horizontally, run multiple worker instances; SQS will distribute
 * messages fairly.
 * </p>
 */
@Slf4j
@Component
public class JobMessageListener {

    private final SqsAsyncClient sqs;
    private final ObjectMapper objectMapper;
    private final String queueUrl;
    private final JobLauncher jobLauncher;
    private final Job exportJob;

    private final int receiveMax; // batch size for receiveMessage
    private final int visibilityTimeoutSeconds; // initial visibility (must exceed typical job time or be extended)
    private final int extendEverySeconds; // how often to extend visibility while job is running

    public JobMessageListener(
            SqsAsyncClient sqs,
            ObjectMapper objectMapper,
            @Qualifier("reportingJobsQueueUrl") Optional<String> queueUrl,
            JobLauncher jobLauncher,
            @Qualifier("exportJob") Job exportJob,
            @Value("${sqs.receive.max:5}") int receiveMax,
            @Value("${sqs.visibilityTimeoutSeconds:300}") int visibilityTimeoutSeconds,
            @Value("${sqs.extendEverySeconds:120}") int extendEverySeconds) {
        this.sqs = sqs;
        this.objectMapper = objectMapper;
        this.queueUrl = queueUrl.filter(u -> !u.isBlank())
                .orElseThrow(() -> new IllegalStateException("SQS queueUrl is not configured"));
        this.jobLauncher = jobLauncher;
        this.exportJob = exportJob;
        this.receiveMax = Math.max(1, Math.min(receiveMax, 10)); // AWS max = 10
        this.visibilityTimeoutSeconds = Math.max(30, visibilityTimeoutSeconds);
        this.extendEverySeconds = Math.max(30, extendEverySeconds);
    }

    /**
     * Poll loop. Kept simple, predictable, and back-pressure friendly:
     * we only fetch a handful of messages and launch one job at a time per
     * instance.
     *
     * Increase instance count for higher throughput.
     */
    @Scheduled(fixedDelayString = "${sqs.poll.fixedDelayMillis:2000}")
    public void poll() {
        try {
            var req = ReceiveMessageRequest.builder()
                    .queueUrl(queueUrl)
                    .maxNumberOfMessages(receiveMax)
                    .waitTimeSeconds(20) // long polling
                    .visibilityTimeout(visibilityTimeoutSeconds)
                    .build();

            var resp = sqs.receiveMessage(req).get();
            List<Message> messages = resp.messages();
            if (messages == null || messages.isEmpty())
                return;

            for (Message m : messages) {
                handleMessage(m);
            }
        } catch (Exception e) {
            log.error("SQS receive failed: {}", e.getMessage(), e);
        }
    }

    private void handleMessage(Message m) {
        final String receiptHandle = m.receiptHandle();
        final String body = m.body();

        JobMessage msg;
        try {
            msg = JobMessage.fromJson(objectMapper, body);
        } catch (IllegalArgumentException ex) {
            log.error("Dropping invalid job payload: {}", ex.getMessage());
            // Malformed → delete to avoid poison loop; DLQ won't help with invalid JSON
            deleteSilently(receiptHandle);
            return;
        }

        log.info("Starting export job: tenant={}, jobId={}, type={}, window=[{}..{}]",
                msg.getTenantId(), msg.getJobId(), msg.getType(), msg.getFrom(), msg.getTo());

        // Launch Batch job with parameters
        var params = new JobParametersBuilder()
                .addString("tenantId", msg.getTenantId())
                .addString("jobId", msg.getJobId())
                .addString("type", msg.getType())
                .addString("from", msg.getFrom().toString())
                .addString("to", msg.getTo().toString())
                .addString("format", msg.getFormat())
                .addString("compression", msg.getCompression())
                // Ensure uniqueness so reruns don't clash unless you design a restartable job
                .addLong("launchTs", System.currentTimeMillis())
                .toJobParameters();

        final Instant start = Instant.now();

        try {
            // Run the job and extend visibility periodically while it runs
            var extender = scheduleVisibilityExtensions(receiptHandle);
            try {
                jobLauncher.run(exportJob, params); // blocks until job completion with default SimpleJobLauncher
            } finally {
                extender.cancel(true);
            }

            log.info("Export job finished OK: tenant={}, jobId={}, duration={}s",
                    msg.getTenantId(), msg.getJobId(),
                    Duration.between(start, Instant.now()).toSeconds());

            // delete on success
            deleteSilently(receiptHandle);

        } catch (Exception e) {
            log.error("Export job failed: tenant={}, jobId={}, err={}",
                    msg.getTenantId(), msg.getJobId(), e.getMessage(), e);
            // Do NOT delete: let SQS redrive policy send to DLQ after maxReceiveCount
            // Optionally: reduce visibility so another attempt happens sooner
            shortenVisibility(receiptHandle, 30);
        }
    }

    /**
     * Periodically extends message visibility while a long-running Batch job
     * executes.
     * This prevents duplicate processing by other consumers.
     */
    private CompletableFuture<?> scheduleVisibilityExtensions(String receiptHandle) {
        return CompletableFuture.runAsync(() -> {
            try {
                while (!Thread.currentThread().isInterrupted()) {
                    Thread.sleep(extendEverySeconds * 1000L);
                    changeVisibility(receiptHandle, visibilityTimeoutSeconds);
                }
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                log.warn("Visibility extension failed: {}", e.toString());
            }
        });
    }

    private void changeVisibility(String receiptHandle, int seconds) {
        try {
            sqs.changeMessageVisibility(ChangeMessageVisibilityRequest.builder()
                    .queueUrl(queueUrl)
                    .receiptHandle(receiptHandle)
                    .visibilityTimeout(seconds)
                    .build()).get();
            log.debug("Extended visibility for {}s", seconds);
        } catch (Exception e) {
            log.warn("changeMessageVisibility error: {}", e.toString());
        }
    }

    private void shortenVisibility(String receiptHandle, int seconds) {
        try {
            sqs.changeMessageVisibility(ChangeMessageVisibilityRequest.builder()
                    .queueUrl(queueUrl)
                    .receiptHandle(receiptHandle)
                    .visibilityTimeout(seconds)
                    .build()).get();
        } catch (Exception e) {
            log.debug("shorten visibility failed (ignored): {}", e.toString());
        }
    }

    private void deleteSilently(String receiptHandle) {
        try {
            sqs.deleteMessage(DeleteMessageRequest.builder()
                    .queueUrl(queueUrl)
                    .receiptHandle(receiptHandle)
                    .build()).get();
        } catch (Exception e) {
            log.debug("deleteMessage failed (ignored): {}", e.toString());
        }
    }
}
