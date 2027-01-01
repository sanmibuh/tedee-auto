package org.sanmibuh.ddd.adapter.outbox;

import java.time.Clock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.sanmibuh.ddd.adapter.EventSubscriberResolver;
import org.sanmibuh.ddd.domain.NoSubscribersRequired;
import org.springframework.transaction.support.TransactionOperations;

@Slf4j
@RequiredArgsConstructor
final class OutboxDispatcher {

  private final OutboxEventStore store;
  private final EventTypeResolver typeResolver;
  private final EventPayloadMapper payloadMapper;
  private final EventSubscriberResolver subscriberResolver;
  private final TransactionOperations transactions;
  private final Clock clock;
  private final OutboxBackoff backoff;

  void dispatch(final PendingEvent pending) {
    try {
      transactions.executeWithoutResult(status -> deliverAndArchive(pending));
    } catch (final MissingEventHandlerException | UnknownEventTypeException failure) {
      log.error(
          "Outbox event {} of type {} cannot be delivered and stays pending",
          pending.id(),
          pending.eventType(),
          failure);
      recordFailure(pending, failure);
    } catch (final RuntimeException failure) {
      log.warn(
          "Outbox event {} of type {} failed and stays pending",
          pending.id(),
          pending.eventType(),
          failure);
      recordFailure(pending, failure);
    }
  }

  private void recordFailure(final PendingEvent pending, final RuntimeException failure) {
    transactions.executeWithoutResult(status ->
        store
            .lockPendingAttemptCount(pending.id())
            .ifPresent(attemptCount -> {
              final var now = clock.instant();
              store.recordAttempt(pending.id(), now);
              store.recordFailure(
                  pending.id(), now.plus(backoff.delayAfter(attemptCount)), failure);
            }));
  }

  private void deliverAndArchive(final PendingEvent pending) {
    if (!store.lockHead(pending.id(), clock.instant())) {
      return;
    }
    final var eventType = typeResolver.resolve(pending.eventType());
    final var event = payloadMapper.read(eventType, pending.payload());
    final var handlers = subscriberResolver.handlersFor(event);
    if (handlers.isEmpty() && !eventType.isAnnotationPresent(NoSubscribersRequired.class)) {
      throw new MissingEventHandlerException(pending.eventType());
    }
    handlers.forEach(handler -> handler.handle(event));
    store.recordAttempt(pending.id(), clock.instant());
    store.archive(pending.id());
  }
}
