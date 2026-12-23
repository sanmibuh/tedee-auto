package org.sanmibuh.ddd.adapter.outbox;

import java.util.concurrent.Executor;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
final class OutboxPostCommitSignal {

  private final Executor executor;
  private final OutboxWorker worker;

  void signal() {
    // No-op
  }
}
