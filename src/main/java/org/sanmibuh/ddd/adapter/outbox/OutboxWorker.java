package org.sanmibuh.ddd.adapter.outbox;

import java.time.Clock;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.core.LockProvider;

@RequiredArgsConstructor
final class OutboxWorker {

  private final OutboxEventStore store;
  private final LockProvider lockProvider;
  private final OutboxDispatcher dispatcher;
  private final Clock clock;
  private final int batchSize;
  private final Duration lockLease;

  void processBatch() {
    throw new UnsupportedOperationException();
  }
}
