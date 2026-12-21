package org.sanmibuh.ddd.adapter.outbox;

import java.time.Clock;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.adapter.EventSubscriberResolver;
import org.springframework.transaction.support.TransactionOperations;

@RequiredArgsConstructor
final class OutboxDispatcher {

  private final OutboxEventStore store;
  private final EventTypeResolver typeResolver;
  private final EventPayloadMapper payloadMapper;
  private final EventSubscriberResolver subscriberResolver;
  private final TransactionOperations transactions;
  private final Clock clock;
  private final Duration retryDelay;

  void dispatch(final PendingEvent pending) {
    try {
      transactions.executeWithoutResult(status -> deliverAndArchive(pending));
    } catch (final RuntimeException failure) {
      recordFailure(pending, failure);
    }
  }

  private void recordFailure(final PendingEvent pending, final RuntimeException failure) {
    final var now = clock.instant();
    transactions.executeWithoutResult(status -> {
      store.recordAttempt(pending.id(), now);
      store.recordFailure(pending.id(), now.plus(retryDelay), failure);
    });
  }

  private void deliverAndArchive(final PendingEvent pending) {
    final var eventType = typeResolver.resolve(pending.eventType());
    final var event = payloadMapper.read(eventType, pending.payload());
    subscriberResolver.handlersFor(event).forEach(handler -> handler.handle(event));
    store.archive(pending.id());
  }
}
