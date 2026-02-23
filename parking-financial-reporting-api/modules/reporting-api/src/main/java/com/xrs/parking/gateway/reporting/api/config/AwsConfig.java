package com.xrs.parking.gateway.reporting.api.config;

import java.net.URI;
import java.time.Duration;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.http.nio.netty.NettyNioAsyncHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;

/**
 * AWS SDK v2 configuration for:
 * <ul>
 * <li>S3 client (server-side operations, optional in API),</li>
 * <li>S3 presigner (primary for presigned GET links),</li>
 * <li>SQS async client (enqueue report jobs).</li>
 * </ul>
 *
 * <p>
 * Endpoint overrides support LocalStack for local/dev runs.
 * </p>
 *
 * Properties:
 * 
 * <pre>
 *   aws.region=us-east-1
 *   aws.s3.endpoint=          (optional, e.g. http://localhost:4566)
 *   aws.s3.bucket=financial-reports
 *   aws.sqs.queueUrl=...
 * </pre>
 */
@Configuration
public class AwsConfig {

    @Value("${aws.region:us-east-1}")
    private String region;

    @Value("${aws.s3.endpoint:}")
    private Optional<String> s3Endpoint; // e.g., http://localhost:4566 for LocalStack

    @Value("${aws.s3.bucket:financial-reports}")
    private String bucket;

    @Value("${aws.sqs.queueUrl:}")
    private Optional<String> queueUrl;

    @Bean
    public AwsCredentialsProvider awsCredentialsProvider() {
        // Default provider chain: env → system props → profile → container/EC2 roles
        return DefaultCredentialsProvider.create();
    }

    @Bean
    public S3Presigner s3Presigner(AwsCredentialsProvider creds) {
        var builder = S3Presigner.builder()
                .region(Region.of(region))
                .credentialsProvider(creds);
        s3Endpoint.map(URI::create).ifPresent(uri -> builder.endpointOverride(uri));
        return builder.build();
    }

    /**
     * S3 client is optional for the API (most operations rely on presigning),
     * but it is useful for metadata queries or health-checks.
     */
    @Bean
    public S3Client s3Client(AwsCredentialsProvider creds) {
        var override = ClientOverrideConfiguration.builder()
                .apiCallTimeout(Duration.ofSeconds(30))
                .apiCallAttemptTimeout(Duration.ofSeconds(15))
                .build();

        var builder = S3Client.builder()
                .region(Region.of(region))
                .credentialsProvider(creds)
                .overrideConfiguration(override);

        s3Endpoint.map(URI::create).ifPresent(builder::endpointOverride);
        return builder.build();
    }

    /**
     * Asynchronous SQS client used by the API to publish job messages.
     * Worker will consume them.
     */
    @Bean
    public SqsAsyncClient sqsAsyncClient(AwsCredentialsProvider creds) {
        var builder = SqsAsyncClient.builder()
                .region(Region.of(region))
                .credentialsProvider(creds);
        // For LocalStack we can point SQS to the same endpoint; otherwise leave
        // default.
        s3Endpoint.map(URI::create).ifPresent(builder::endpointOverride);
        return builder.build();
    }

    // --- Convenience accessors (optional) ---

    /** Default S3 bucket name for presigned URLs (injected into services). */
    @Bean
    public String reportingBucket() {
        return this.bucket;
    }

    /** The queue URL as a String bean (optional if you configure it elsewhere). */
    @Bean(name = "reportingJobsQueueUrl")
    public Optional<String> reportingJobsQueueUrl() {
        return this.queueUrl;
    }
}
