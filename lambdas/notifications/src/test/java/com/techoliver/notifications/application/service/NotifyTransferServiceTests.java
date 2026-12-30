package com.techoliver.notifications.application.service;

import com.techoliver.notifications.application.port.out.SentNotifications;
import com.techoliver.notifications.domain.Notification;
import com.techoliver.notifications.domain.TransferCompleted;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

class NotifyTransferServiceTests {

    private static final String MARIA = "maria@mybank.test";
    private static final String JOAO = "joao@mybank.test";
    private static final TransferCompleted EVENT = new TransferCompleted(UUID.randomUUID(), Instant.EPOCH,
            BigDecimal.TEN, new TransferCompleted.Party("Maria Silva", MARIA),
            new TransferCompleted.Party("João Souza", JOAO));

    private final List<String> delivered = new ArrayList<>();
    private final Set<String> unreachable = new HashSet<>();
    private final NotifyTransferService service = new NotifyTransferService(this::deliver, new InMemory());

    @Test
    void notifiesBothPeople() {
        assertThat(service.notify(EVENT)).isEqualTo(2);
        assertThat(delivered).containsExactly(MARIA, JOAO);
    }

    @Test
    void ignoresARepeatedEvent() {
        service.notify(EVENT);

        assertThat(service.notify(EVENT)).isZero();
        assertThat(delivered).hasSize(2);
    }

    @Test
    void aRetryOnlyNotifiesWhoWasLeftOut() {
        unreachable.add(MARIA);
        assertThatIllegalStateException().isThrownBy(() -> service.notify(EVENT));
        assertThat(delivered).containsExactly(JOAO);

        unreachable.clear();
        assertThat(service.notify(EVENT)).isEqualTo(1);
        assertThat(delivered).containsExactly(JOAO, MARIA);
    }

    private void deliver(Notification notification) {
        if (unreachable.contains(notification.to())) {
            throw new IllegalStateException("unreachable");
        }
        delivered.add(notification.to());
    }

    private static class InMemory implements SentNotifications {

        private final Set<String> ids = new HashSet<>();

        @Override
        public boolean contains(String notificationId) {
            return ids.contains(notificationId);
        }

        @Override
        public void add(String notificationId) {
            ids.add(notificationId);
        }
    }
}
