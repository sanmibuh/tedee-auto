package org.sanmibuh.ddd.adapter.outbox;

import java.time.Clock;
import java.util.Optional;
import java.util.concurrent.Executors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RequiredArgsConstructor
final class OutboxWorker {

  private final OutboxEventStore store;
  private final OutboxDispatcher dispatcher;
  private final Clock clock;
  private final int batchSize;
  private final int concurrency;

  void processBatch() {
    try (final var executor =
        Executors.newFixedThreadPool(concurrency, Thread.ofVirtual().factory())) {
      store
          .findDispatchable(clock.instant(), batchSize)
          .forEach(candidate -> executor.execute(() -> dispatchSafely(candidate)));
    }
  }

  private void dispatchSafely(final PendingEvent candidate) {
    try {
      drain(candidate);
    } catch (final RuntimeException failure) {
      log.error(
          "Outbox dispatch of aggregate {} {} failed unexpectedly",
          candidate.aggregateType(),
          candidate.aggregateId(),
          failure);
    }
  }

  private void drain(final PendingEvent candidate) {
    var head = findHead(candidate);
    for (var processed = 0; processed < batchSize && head.isPresent(); processed++) {
      final var current = head.get();
      dispatcher.dispatch(current);
      head = findHead(candidate).filter(next -> !next.id().equals(current.id()));
    }
  }

  private Optional<PendingEvent> findHead(final PendingEvent candidate) {
    return store.findHead(candidate.aggregateType(), candidate.aggregateId(), clock.instant());
  }
}
