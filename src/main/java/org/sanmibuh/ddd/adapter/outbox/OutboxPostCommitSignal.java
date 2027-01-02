package org.sanmibuh.ddd.adapter.outbox;

import lombok.RequiredArgsConstructor;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@RequiredArgsConstructor
final class OutboxPostCommitSignal {

  private final OutboxWorker worker;

  void signal() {
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCommit() {
            worker.trigger();
          }
        });
  }
}
