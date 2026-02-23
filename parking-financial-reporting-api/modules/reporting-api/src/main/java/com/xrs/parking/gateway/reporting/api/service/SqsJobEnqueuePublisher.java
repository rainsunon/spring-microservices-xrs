package com.xrs.parking.gateway.reporting.api.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xrs.parking.gateway.reporting.api.dto.ReportCreateRequest;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;
import software.amazon.awssdk.services.sqs.model.MessageAttributeValue;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;

/**
 * AWS SQS implementation of {@link JobEnqueuePublisher}.
 *
 * <p>
 * Features:
 * <ul>
 * <li>Detects FIFO queues by URL suffix ".fifo" and sets
 * MessageGroupId = {@code tenantId}, MessageDeduplicationId =
 * {@code jobId}.</li>
 * <li>Adds message attributes for quick filtering: {@code tenantId},
 * {@code jobId}, {@code type}.</li>
 * <li>Serializes a compact JSON payload consumed by the worker.</li>
 * </ul>
 */
@Slf4j
@Service
public class SqsJobEnqueuePublisher implements JobEnqueuePublisher {

    private final SqsAsyncClient sqs;
    private final ObjectMapper objectMapper;
    private final Supplier<String> queueUrlSupplier;

    /**
     * @param sqs                   configured in
     *                              {@link com.xrs.parking.gateway.reporting.api.config.AwsConfig}
     * @param reportingJobsQueueUrl Optional queue URL bean; if empty, publishing
     *                              will fail fast.
     * @param objectMapper          shared Jackson mapper (configured by
     *                              {@code JacksonConfig})
     */
    public SqsJobEnqueuePublisher(
            SqsAsyncClient sqs,
            @Qualifier("reportingJobsQueueUrl") Optional<String> reportingJobsQueueUrl,
            ObjectMapper objectMapper) {
        this.sqs = Objects.requireNonNull(sqs, "sqs");
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper");
        this.queueUrlSupplier = () -> reportingJobsQueueUrl
                .filter(u -> !u.isBlank())
                .orElseThrow(() -> new IllegalStateException("SQS queueUrl is not configured"));
    }

    @Override
    public void publish(String tenantId, String jobId, ReportCreateRequest req) {
        final String queueUrl = queueUrlSupplier.get();
        final boolean fifo = queueUrl.endsWith(".fifo");

        final String body = toJson(new Payload(
                tenantId,
                jobId,
                req.getReportType(),
                req.getFrom(),
                req.getTo(),
                req.getFormat().name(),
                req.getCompression().name()));

        var builder = SendMessageRequest.builder()
                .queueUrl(queueUrl)
                .messageBody(body)
                .messageAttributes(Map.of(
                        "tenantId", attr(tenantId),
                        "jobId", attr(jobId),
                        "type", attr(req.getReportType())));

        if (fifo) {
            builder = builder
                    .messageGroupId(tenantId)
                    .messageDeduplicationId(jobId); // idempotent per job
        }

        try {
            // Async publish - no blocking wait
            sqs.sendMessage(builder.build())
                    .thenAccept(response -> {
                        log.debug("Enqueued job to SQS: tenant={}, jobId={}, fifo={}, messageId={}",
                                tenantId, jobId, fifo, response.messageId());
                    })
                    .exceptionally(e -> {
                        log.error("Failed to enqueue job to SQS (tenant={}, jobId={}): {}", tenantId, jobId,
                                e.toString());
                        throw new RuntimeException("Failed to enqueue job to SQS", e);
                    });
        } catch (Exception e) {
            // Surface as 5xx at API layer; logs include payload essentials
            log.error("Failed to enqueue job to SQS (tenant={}, jobId={}): {}", tenantId, jobId, e.toString());
            throw new RuntimeException("Failed to enqueue job to SQS", e);
        }
    }

    private static MessageAttributeValue attr(String v) {
        return MessageAttributeValue.builder()
                .dataType("String")
                .stringValue(v)
                .build();
    }

    private String toJson(Payload p) {
        try {
            return objectMapper.writeValueAsString(p);
        } catch (JsonProcessingException e) {
            // Largely impossible with our simple payload; still fail fast
            throw new IllegalStateException("Unable to serialize SQS payload", e);
        }
    }

    /**
     * Minimal, stable worker payload. Keep names lowercase for cross-language
     * consumers.
     */
    public record Payload(
            String tenantId,
            String jobId,
            String type,
            OffsetDateTime from,
            OffsetDateTime to,
            String format,
            String compression) {
        public byte[] toBytes() {
            return toString().getBytes(StandardCharsets.UTF_8);
        }
    }
}
