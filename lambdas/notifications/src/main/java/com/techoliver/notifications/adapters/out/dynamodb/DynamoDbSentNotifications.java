package com.techoliver.notifications.adapters.out.dynamodb;

import com.techoliver.notifications.application.port.out.SentNotifications;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

import java.time.Clock;
import java.time.Duration;
import java.util.Map;

public class DynamoDbSentNotifications implements SentNotifications {

    /** Longer than a message can wait in the queue and then in the DLQ, which keeps it for 14 days. */
    private static final Duration KEPT_FOR = Duration.ofDays(30);

    private final DynamoDbClient dynamoDb;
    private final String table;
    private final Clock clock;

    public DynamoDbSentNotifications(DynamoDbClient dynamoDb, String table, Clock clock) {
        this.dynamoDb = dynamoDb;
        this.table = table;
        this.clock = clock;
    }

    @Override
    public boolean contains(String notificationId) {
        return dynamoDb.getItem(request -> request.tableName(table)
                .key(Map.of("id", AttributeValue.fromS(notificationId)))
                .consistentRead(true)).hasItem();
    }

    @Override
    public void add(String notificationId) {
        var expiresAt = clock.instant().plus(KEPT_FOR).getEpochSecond();
        dynamoDb.putItem(request -> request.tableName(table).item(Map.of(
                "id", AttributeValue.fromS(notificationId),
                "expiresAt", AttributeValue.fromN(String.valueOf(expiresAt)))));
    }
}
