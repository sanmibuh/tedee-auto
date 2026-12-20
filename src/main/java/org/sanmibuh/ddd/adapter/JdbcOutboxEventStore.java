package org.sanmibuh.ddd.adapter;

import java.util.List;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.JdbcTransactionObjectSupport;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@RequiredArgsConstructor
final class JdbcOutboxEventStore implements OutboxEventStore {

  private final DataSource dataSource;

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void append(
      final String aggregateType, final String aggregateId, final List<EventEnvelope> events) {
    if (!sharesTransactionConnection()) {
      throw new IllegalStateException("Outbox data source must participate in the transaction");
    }
    final var jdbc = new JdbcTemplate(dataSource);
    for (final var event : events) {
      jdbc.update(
          """
          INSERT INTO outbox_pending (event_id, event_type, aggregate_type, aggregate_id, payload)
          VALUES (?, ?, ?, ?, ? FORMAT JSON)
          """,
          event.id(),
          event.eventType(),
          aggregateType,
          aggregateId,
          event.payload());
    }
  }

  @SuppressWarnings("ReferenceEquality")
  private boolean sharesTransactionConnection() {
    return TransactionAspectSupport.currentTransactionStatus()
            instanceof DefaultTransactionStatus status
        && status.getTransaction() instanceof JdbcTransactionObjectSupport transaction
        && transaction.hasConnectionHolder()
        && transaction.getConnectionHolder()
            == TransactionSynchronizationManager.getResource(dataSource);
  }
}
