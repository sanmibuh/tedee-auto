package org.sanmibuh.ddd.adapter;

import java.util.List;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
final class JdbcOutboxEventStore implements OutboxEventStore {

  private final DataSource dataSource;

  @Override
  public void append(
      final String aggregateType, final String aggregateId, final List<EventEnvelope> events) {
    throw new UnsupportedOperationException();
  }
}
