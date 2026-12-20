package org.sanmibuh.ddd.adapter;

import java.util.List;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@RequiredArgsConstructor
final class JdbcOutboxEventStore implements OutboxEventStore {

  private final DataSource dataSource;

  @Override
  public void append(
      final String aggregateType, final String aggregateId, final List<EventEnvelope> events) {
    if (!TransactionSynchronizationManager.isActualTransactionActive()) {
      throw new IllegalStateException("Outbox publication requires an active transaction");
    }
    throw new UnsupportedOperationException();
  }
}
