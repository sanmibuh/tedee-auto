package org.sanmibuh.ddd.adapter;

import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.JdbcTransactionObjectSupport;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@RequiredArgsConstructor
final class JdbcOutboxEventStore implements OutboxEventStore {

  private static final String ADVANCE_POSITION =
      """
      UPDATE outbox_sequence SET last_position = last_position + 1
      WHERE aggregate_type = ? AND aggregate_id = ?
      """;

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
      final var position = nextPosition(jdbc, aggregateType, aggregateId);
      jdbc.update(
          """
          INSERT INTO outbox_pending
            (event_id, event_type, aggregate_type, aggregate_id, aggregate_position, payload)
          VALUES (?, ?, ?, ?, ?, ? FORMAT JSON)
          """,
          event.id(),
          event.eventType(),
          aggregateType,
          aggregateId,
          position,
          event.payload());
    }
  }

  @Override
  public void archive(final UUID eventId) {
    throw new UnsupportedOperationException();
  }

  private long nextPosition(
      final JdbcTemplate jdbc, final String aggregateType, final String aggregateId) {
    if (jdbc.update(ADVANCE_POSITION, aggregateType, aggregateId) == 0) {
      try {
        jdbc.update(
            """
            INSERT INTO outbox_sequence (aggregate_type, aggregate_id, last_position)
            VALUES (?, ?, 1)
            """,
            aggregateType,
            aggregateId);
        return 1;
      } catch (final DuplicateKeyException _) {
        // A competing transaction may have created the sequence while this insert waited.
        jdbc.update(ADVANCE_POSITION, aggregateType, aggregateId);
      }
    }
    return jdbc.queryForList(
            """
            SELECT last_position FROM outbox_sequence
            WHERE aggregate_type = ? AND aggregate_id = ?
            """,
            Long.class,
            aggregateType,
            aggregateId)
        .getFirst();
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
