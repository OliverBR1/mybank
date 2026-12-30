package com.techoliver.accounts.adapters.in.messaging;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sqs.SqsClient;

import java.net.URI;

@Configuration
@EnableConfigurationProperties(EventsProperties.class)
class MessagingConfig {

    /** An endpoint means the local emulator, which accepts any credentials. Leave it empty to use the real AWS. */
    @Bean
    SqsClient sqsClient(@Value("${mybank.aws.region}") String region,
                        @Value("${mybank.aws.endpoint}") String endpoint) {
        var client = SqsClient.builder().region(Region.of(region));
        if (!endpoint.isBlank()) {
            client.endpointOverride(URI.create(endpoint))
                    .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test")));
        }
        return client.build();
    }
}
