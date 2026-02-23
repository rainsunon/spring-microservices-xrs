package com.xrs.parking.gateway.reporting.worker.config;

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
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;

/**
 * High-throughput AWS clients for the worker:
 * <ul>
 * <li><b>S3AsyncClient</b> + <b>S3TransferManager</b> for efficient multipart
 * uploads.</li>
 * <li><b>SqsAsyncClient</b> for message consumption (long-poll).</li>
 * </ul>
 * Local/dev is supported via endpoint override (e.g., LocalStack).
 */
@Configuration
public class AwsConfig {

        @Value("${aws.region:us-east-1}")
        private String region;

        /**
         * Optional S3/SQS endpoint override (e.g., http://localhost:4566 for
         * LocalStack).
         */
        @Value("${aws.s3.endpoint:}")
        private Optional<String> endpointOverride;

        @Bean
        AwsCredentialsProvider awsCredentialsProvider() {
                // Env → System props → Profile → ECS/EC2 role
                return DefaultCredentialsProvider.create();
        }

        @Bean
        S3AsyncClient s3AsyncClient(AwsCredentialsProvider creds) {
                var http = NettyNioAsyncHttpClient.builder()
                                .maxConcurrency(256) // tune for instance size
                                .readTimeout(Duration.ofSeconds(60))
                                .writeTimeout(Duration.ofSeconds(60))
                                .build();

                var override = ClientOverrideConfiguration.builder()
                                .apiCallTimeout(Duration.ofMinutes(5))
                                .apiCallAttemptTimeout(Duration.ofSeconds(90))
                                .build();

                var builder = S3AsyncClient.builder()
                                .httpClient(http)
                                .overrideConfiguration(override)
                                .credentialsProvider(creds)
                                .region(Region.of(region));

                endpointOverride.map(URI::create).ifPresent(builder::endpointOverride);
                return builder.build();
        }

        @Bean
        SqsAsyncClient sqsAsyncClient(AwsCredentialsProvider creds) {
                var http = NettyNioAsyncHttpClient.builder()
                                .maxConcurrency(128)
                                .readTimeout(Duration.ofSeconds(70)) // slightly above long-poll wait time
                                .build();

                var builder = SqsAsyncClient.builder()
                                .httpClient(http)
                                .credentialsProvider(creds)
                                .region(Region.of(region));

                endpointOverride.map(URI::create).ifPresent(builder::endpointOverride);
                return builder.build();
        }
}
