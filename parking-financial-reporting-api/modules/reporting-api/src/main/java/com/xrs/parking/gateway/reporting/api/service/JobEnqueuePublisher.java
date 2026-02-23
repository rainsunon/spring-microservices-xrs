package com.xrs.parking.gateway.reporting.api.service;

import com.xrs.parking.gateway.reporting.api.dto.ReportCreateRequest;

/**
 * Publishes report jobs to an asynchronous queue (SQS) for the worker to
 * consume.
 *
 * <p>
 * Implementations must guarantee:
 * <ul>
 * <li>Per-tenant isolation via message attributes.</li>
 * <li>Idempotent behavior when using FIFO queues
 * (MessageGroupId/DeduplicationId).</li>
 * <li>Reasonable failure reporting/logging; throw a runtime exception
 * if the request cannot be enqueued (so the API can signal 5xx).</li>
 * </ul>
 */
public interface JobEnqueuePublisher {

    /**
     * Publish a new job message for the given tenant & job id.
     *
     * @param tenantId required tenant identifier
     * @param jobId    required job identifier (e.g., ULID/UUID string)
     * @param request  original (validated) request snapshot; minimal fields will be
     *                 serialized
     */
    void publish(String tenantId, String jobId, ReportCreateRequest request);
}
