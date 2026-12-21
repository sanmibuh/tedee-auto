package org.sanmibuh.ddd.adapter.outbox;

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

  void dispatch(final PendingEvent pending) {
    throw new UnsupportedOperationException();
  }
}
