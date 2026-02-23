package com.xrs.parking.gateway.reporting.worker.job.step;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import lombok.Builder;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.core.async.AsyncRequestBody;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.model.ObjectCannedACL;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.ServerSideEncryption;
import software.amazon.awssdk.services.s3.model.Tag;
import software.amazon.awssdk.services.s3.model.Tagging;

/**
 * S3 uploader using AWS SDK v2 S3AsyncClient for efficient uploads.
 */
@Slf4j
public final class S3MultipartUploader {

    private final S3AsyncClient s3;

    public S3MultipartUploader(S3AsyncClient s3) {
        this.s3 = Objects.requireNonNull(s3, "s3AsyncClient");
    }

    public Result uploadFile(Path file, String bucket, String key, Options opt) {
        Objects.requireNonNull(file, "file");
        Objects.requireNonNull(bucket, "bucket");
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(opt, "opt");

        final Instant start = Instant.now();

        try {
            PutObjectRequest.Builder put = PutObjectRequest.builder()
                    .bucket(bucket)
                    .key(key);

            if (opt.bucketOwnerFullControl) {
                put.acl(ObjectCannedACL.BUCKET_OWNER_FULL_CONTROL);
            }
            if (!opt.metadata.isEmpty()) {
                put.metadata(opt.metadata);
            }
            if (!opt.tags.isEmpty()) {
                put.tagging(Tagging.builder()
                        .tagSet(opt.tags.entrySet().stream()
                                .map(e -> Tag.builder().key(e.getKey()).value(e.getValue()).build())
                                .toList())
                        .build());
            }
            if (opt.kmsKeyId.isPresent()) {
                put.serverSideEncryption(ServerSideEncryption.AWS_KMS)
                        .ssekmsKeyId(opt.kmsKeyId.get());
            }

            long fileSize = Files.size(file);
            var putReq = put.contentLength(fileSize).build();

            var resp = s3.putObject(putReq, AsyncRequestBody.fromFile(file)).join();

            Instant end = Instant.now();
            long durationSec = java.time.temporal.ChronoUnit.SECONDS.between(start, end);

            return Result.builder()
                    .etag(resp.eTag())
                    .size(fileSize)
                    .durationSeconds(durationSec)
                    .build();
        } catch (Exception e) {
            log.error("Failed to upload {} to s3://{}/{}: {}", file, bucket, key, e.getMessage(), e);
            throw new RuntimeException("S3 upload failed", e);
        }
    }

    @Value
    @Builder
    public static class Options {
        @Builder.Default
        Map<String, String> metadata = Map.of();
        @Builder.Default
        Map<String, String> tags = Map.of();
        @Builder.Default
        Optional<String> kmsKeyId = Optional.empty();
        @Builder.Default
        boolean bucketOwnerFullControl = false;
    }

    @Value
    @Builder
    public static class Result {
        String etag;
        long size;
        long durationSeconds;
    }
}
