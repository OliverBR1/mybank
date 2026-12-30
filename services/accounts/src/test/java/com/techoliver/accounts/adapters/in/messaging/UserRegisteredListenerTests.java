package com.techoliver.accounts.adapters.in.messaging;

import org.junit.jupiter.api.Test;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.GetQueueUrlRequest;
import software.amazon.awssdk.services.sqs.model.GetQueueUrlResponse;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageResponse;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class UserRegisteredListenerTests {

    /** Its thread used to end in silence when it ran before the end of start(). It takes many starts to see it. */
    @Test
    void alwaysReadsTheQueueAfterStarting() throws InterruptedException {
        for (var i = 0; i < 2000; i++) {
            var queue = new EmptyQueue();
            var listener = new UserRegisteredListener(queue, command -> true, JsonMapper.shared(),
                    new EventsProperties("user-registered", Duration.ofSeconds(1)));
            listener.start();
            try {
                assertThat(queue.reading.await(5, TimeUnit.SECONDS)).as("reading after start %d", i).isTrue();
            } finally {
                listener.stop();
            }
        }
    }

    /** Waits for messages until the listener stops, like the long polling of SQS. */
    private static final class EmptyQueue implements SqsClient {

        private final CountDownLatch reading = new CountDownLatch(1);

        @Override
        public GetQueueUrlResponse getQueueUrl(GetQueueUrlRequest request) {
            return GetQueueUrlResponse.builder().queueUrl("http://localhost/" + request.queueName()).build();
        }

        @Override
        public ReceiveMessageResponse receiveMessage(ReceiveMessageRequest request) {
            reading.countDown();
            try {
                Thread.sleep(Duration.ofMinutes(1));
                return ReceiveMessageResponse.builder().build();
            } catch (InterruptedException e) {
                throw SdkClientException.create("Interrupted", e);
            }
        }

        @Override
        public String serviceName() {
            return SERVICE_NAME;
        }

        @Override
        public void close() {
            // Nothing to close.
        }
    }
}
