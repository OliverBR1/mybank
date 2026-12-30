package com.techoliver.accounts.adapters.out.outbox;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sns.SnsClient;

import java.net.URI;
import java.time.Duration;

@Configuration
@EnableScheduling
@EnableConfigurationProperties(OutboxProperties.class)
class OutboxConfig {

    /** An endpoint means the local emulator, which accepts any credentials. Leave it empty to use the real AWS. */
    @Bean
    SnsClient snsClient(@Value("${mybank.aws.region}") String region,
                        @Value("${mybank.aws.endpoint}") String endpoint) {
        var client = SnsClient.builder()
                .region(Region.of(region))
                .overrideConfiguration(override -> override
                        .apiCallAttemptTimeout(Duration.ofSeconds(3))
                        .apiCallTimeout(Duration.ofSeconds(10)));
        if (!endpoint.isBlank()) {
            client.endpointOverride(URI.create(endpoint))
                    .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test")));
        }
        return client.build();
    }
}
