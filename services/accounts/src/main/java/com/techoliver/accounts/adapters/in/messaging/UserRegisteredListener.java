package com.techoliver.accounts.adapters.in.messaging;

import com.techoliver.accounts.application.port.in.OpenAccountUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.Message;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.UUID;

/**
 * Opens an account for each new user. A message is removed only after it succeeds. Otherwise SQS delivers it
 * again and, after five failures, moves it to the DLQ.
 */
@Component
class UserRegisteredListener implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(UserRegisteredListener.class);
    private static final String CORRELATION_ID = "correlationId";
    private static final Duration STOP_TIMEOUT = Duration.ofSeconds(10);

    private final SqsClient sqs;
    private final OpenAccountUseCase openAccount;
    private final JsonMapper json;
    private final EventsProperties properties;
    private volatile Thread worker;

    UserRegisteredListener(SqsClient sqs, OpenAccountUseCase openAccount, JsonMapper json,
                           EventsProperties properties) {
        this.sqs = sqs;
        this.openAccount = openAccount;
        this.json = json;
        this.properties = properties;
    }

    @Override
    public void start() {
        // Assigned before the start, because the thread ends when it finds no worker.
        worker = Thread.ofPlatform().name("user-registered-listener").unstarted(this::listen);
        worker.start();
    }

    @Override
    public void stop() {
        var stopping = worker;
        worker = null;
        if (stopping == null) {
            return;
        }
        stopping.interrupt();
        try {
            stopping.join(STOP_TIMEOUT);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public boolean isRunning() {
        return worker != null;
    }

    private void listen() {
        while (isRunning()) {
            try {
                var queueUrl = sqs.getQueueUrl(request -> request.queueName(properties.userRegisteredQueue()))
                        .queueUrl();
                while (isRunning()) {
                    receive(queueUrl);
                }
            } catch (RuntimeException e) {
                if (isRunning()) {
                    log.warn("Could not read the queue {}, trying again soon: {}",
                            properties.userRegisteredQueue(), e.toString());
                    pause();
                }
            }
        }
    }

    private void receive(String queueUrl) {
        var messages = sqs.receiveMessage(request -> request.queueUrl(queueUrl)
                .maxNumberOfMessages(10)
                .waitTimeSeconds(20)
                .messageAttributeNames(CORRELATION_ID)).messages();
        for (var message : messages) {
            if (handle(message)) {
                sqs.deleteMessage(request -> request.queueUrl(queueUrl).receiptHandle(message.receiptHandle()));
            }
        }
    }

    private boolean handle(Message message) {
        var attribute = message.messageAttributes().get(CORRELATION_ID);
        try (var ignored = MDC.putCloseable(CORRELATION_ID, attribute == null ? null : attribute.stringValue())) {
            try {
                var event = json.readValue(message.body(), UserRegistered.class);
                var opened = openAccount.open(
                        new OpenAccountUseCase.Command(event.userId(), event.name(), event.email()));
                log.info(opened ? "Opened an account for the event {}" : "Ignored the repeated event {}",
                        event.eventId());
                return true;
            } catch (RuntimeException e) {
                log.error("Could not process the message {}", message.messageId(), e);
                return false;
            }
        }
    }

    private void pause() {
        try {
            Thread.sleep(properties.retryDelay());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** The format sent by the users service. Keep it in sync with contracts/user-registered.json. */
    record UserRegistered(UUID eventId, UUID userId, String name, String email) {
    }
}
