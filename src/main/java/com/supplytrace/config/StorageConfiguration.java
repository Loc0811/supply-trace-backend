package com.supplytrace.config;

import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import java.time.Duration;

@Configuration
@ConditionalOnProperty(name="app.storage.enabled",havingValue="true")
public class StorageConfiguration {
    @Bean S3Client s3Client(@Value("${app.storage.endpoint}") URI endpoint,@Value("${app.storage.region}") String region,
        @Value("${app.storage.access-key}") String access,@Value("${app.storage.secret-key}") String secret,@Value("${app.storage.path-style}") boolean pathStyle) {
        return S3Client.builder().endpointOverride(endpoint).region(Region.of(region))
            .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(access,secret)))
            .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(pathStyle).build())
            .overrideConfiguration(ClientOverrideConfiguration.builder().apiCallTimeout(Duration.ofSeconds(3)).apiCallAttemptTimeout(Duration.ofSeconds(2)).build()).build();
    }
    @Bean S3Presigner s3Presigner(@Value("${app.storage.endpoint}") URI endpoint,@Value("${app.storage.region}") String region,
        @Value("${app.storage.access-key}") String access,@Value("${app.storage.secret-key}") String secret,@Value("${app.storage.path-style}") boolean pathStyle) {
        return S3Presigner.builder().endpointOverride(endpoint).region(Region.of(region))
            .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(access,secret)))
            .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(pathStyle).build()).build();
    }
    @Bean HealthIndicator objectStorageHealthIndicator(S3Client client,@Value("${app.storage.bucket}") String bucket) {
        return () -> {try{client.headBucket(b -> b.bucket(bucket));return Health.up().build();}
            catch(Exception ex){return Health.down().withDetail("reason","Object storage bucket is unavailable").build();}};
    }
}
