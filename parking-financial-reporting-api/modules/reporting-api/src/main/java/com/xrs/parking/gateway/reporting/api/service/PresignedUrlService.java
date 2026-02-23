package com.xrs.parking.gateway.reporting.api.service;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;

/**
 * Generates short-lived <b>presigned S3 GET</b> URLs for completed reports.
 *
 * <p>
 * Security notes:
 * <ul>
 * <li>TTL is deliberately short (default 15 minutes).</li>
 * <li>URLs are tenant-scoped at the API layer; the S3 key itself is not exposed
 * across tenants.</li>
 * <li>Bucket must enforce SSE-KMS and deny public ACLs (set at infrastructure
 * level).</li>
 * </ul>
 */
@Service
public class PresignedUrlService {

    private final S3Presigner presigner;
    private final String bucket;
    private final Duration ttl;

    public PresignedUrlService(
            S3Presigner presigner,
            // provided by AwsConfig.reportingBucket()
            String reportingBucket,
            @Value("${presign.ttl-seconds:900}") long ttlSeconds) {
        this.presigner = Objects.requireNonNull(presigner, "presigner");
        this.bucket = Objects.requireNonNull(reportingBucket, "reportingBucket");
        this.ttl = Duration.ofSeconds(ttlSeconds <= 0 ? 900 : ttlSeconds);
    }

    /**
     * Build a presigned GET URL for the given key.
     * 
     * @param s3Key key relative to the configured bucket (must not start with '/')
     */
    public Optional<URI> presign(String s3Key) {
        if (s3Key == null || s3Key.isBlank())
            return Optional.empty();

        var get = GetObjectRequest.builder()
                .bucket(bucket)
                .key(s3Key)
                .build();

        var presign = GetObjectPresignRequest.builder()
                .signatureDuration(ttl)
                .getObjectRequest(get)
                .build();

        try {
            return Optional.of(presigner.presignGetObject(presign).url().toURI());
        } catch (URISyntaxException e) {
            // This should never happen with valid S3 presigned URLs
            return Optional.empty();
        }
    }
}
