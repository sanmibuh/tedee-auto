package org.sanmibuh.ddd.adapter.outbox;

import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.Executors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;

@Slf4j
@RequiredArgsConstructor
final class OutboxWorker {

  private final OutboxEventStore store;
  private final LockProvider lockProvider;
  private final OutboxDispatcher dispatcher;
  private final Clock clock;
  private final int batchSize;
  private final int concurrency;
  private final Duration lockLease;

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
      dispatchLocked(candidate);
    } catch (final RuntimeException failure) {
      log.error(
          "Outbox dispatch of aggregate {} {} failed unexpectedly",
          candidate.aggregateType(),
          candidate.aggregateId(),
          failure);
    }
  }

  private void dispatchLocked(final PendingEvent candidate) {
    final var lockName =
        "outbox-%s-%s".formatted(candidate.aggregateType(), candidate.aggregateId());
    final var now = clock.instant();
    lockProvider
        .lock(new LockConfiguration(now, lockName, lockLease, Duration.ZERO))
        .ifPresent(lock -> {
          try {
            store
                .findHead(candidate.aggregateType(), candidate.aggregateId(), clock.instant())
                .ifPresent(dispatcher::dispatch);
          } finally {
            lock.unlock();
          }
        });
  }
}
