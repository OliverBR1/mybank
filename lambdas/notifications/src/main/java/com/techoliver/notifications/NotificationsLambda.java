package com.techoliver.notifications;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.events.SQSBatchResponse;
import com.amazonaws.services.lambda.runtime.events.SQSEvent;
import com.techoliver.notifications.adapters.in.sqs.TransferCompletedHandler;
import com.techoliver.notifications.adapters.out.dynamodb.DynamoDbSentNotifications;
import com.techoliver.notifications.adapters.out.email.SmtpEmailSender;
import com.techoliver.notifications.application.service.NotifyTransferService;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;

import java.time.Clock;

/**
 * What AWS calls. It is created once and reused while the Lambda stays warm. The variables are set by
 * infra/terraform/notifications.tf, and the AWS SDK finds the region, credentials and endpoint by itself.
 */
public class NotificationsLambda implements RequestHandler<SQSEvent, SQSBatchResponse> {

    private final TransferCompletedHandler handler;

    public NotificationsLambda() {
        var emails = new SmtpEmailSender(variable("SMTP_HOST"), Integer.parseInt(variable("SMTP_PORT")),
                variable("MAIL_FROM"));
        var sent = new DynamoDbSentNotifications(
                DynamoDbClient.builder().httpClientBuilder(UrlConnectionHttpClient.builder()).build(),
                variable("SENT_NOTIFICATIONS_TABLE"), Clock.systemUTC());
        this.handler = new TransferCompletedHandler(new NotifyTransferService(emails, sent));
    }

    @Override
    public SQSBatchResponse handleRequest(SQSEvent batch, Context context) {
        return handler.handle(batch);
    }

    private static String variable(String name) {
        var value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing the environment variable " + name);
        }
        return value;
    }
}
