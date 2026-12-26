package org.sanmibuh.ddd.adapter.outbox;

import java.util.concurrent.Executor;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@RequiredArgsConstructor
final class OutboxPostCommitSignal {

  private final Executor executor;
  private final OutboxWorker worker;

  void signal() {
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCommit() {
            executor.execute(worker::processBatch);
          }
        });
  }
}
