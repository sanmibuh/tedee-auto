package org.sanmibuh.ddd.adapter;

import java.util.List;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@RequiredArgsConstructor
final class JdbcOutboxEventStore implements OutboxEventStore {

  private final DataSource dataSource;

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void append(
      final String aggregateType, final String aggregateId, final List<EventEnvelope> events) {
    if (!TransactionSynchronizationManager.hasResource(dataSource)) {
      throw new IllegalStateException("Outbox data source must participate in the transaction");
    }
    throw new UnsupportedOperationException();
  }
}
