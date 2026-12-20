package org.sanmibuh.ddd.adapter;

import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;

import com.mickaelb.api.AssertHibernateSQLCount;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.sanmibuh.framework.persistence.RepositoryTest;
import org.sanmibuh.tedee.TedeeAutomationApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@RepositoryTest
@ContextConfiguration(classes = TedeeAutomationApplication.class)
@Import(JdbcOutboxEventStore.class)
class JdbcOutboxEventStoreTest {

  @Autowired OutboxEventStore sut;
  @Autowired JdbcTemplate jdbcTemplate;
  private final JsonMapper jsonMapper = JsonMapper.builder().build();

  @Test
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  @AssertHibernateSQLCount
  void should_rejectPublication_whenNoTransactionIsActive() {
    final var event =
        new EventEnvelope(
            UUID.randomUUID(),
            "StubEvent.Occurred",
            """
            {"value": 1}
            """);

    thenThrownBy(() -> sut.append("StubAggregate", "42", List.of(event)))
        .isInstanceOf(IllegalTransactionStateException.class)
        .hasMessageContaining("transaction");
  }

  @Test
  @AssertHibernateSQLCount
  void should_storeEvent_whenTransactionUsesSameDataSource() {
    final var event =
        new EventEnvelope(
            UUID.randomUUID(),
            "StubEvent.Occurred",
            """
            {"value": 1}
            """);
    final var expected =
        new StoredEvent(
            event.id(),
            event.eventType(),
            "StubAggregate",
            "42",
            jsonMapper.readTree(event.payload()));

    sut.append("StubAggregate", "42", List.of(event));

    final var actual =
        jdbcTemplate.queryForObject(
            """
            SELECT event_id, event_type, aggregate_type, aggregate_id, payload
            FROM outbox_pending WHERE event_id = ?
            """,
            (row, rowNumber) ->
                new StoredEvent(
                    row.getObject("event_id", UUID.class),
                    row.getString("event_type"),
                    row.getString("aggregate_type"),
                    row.getString("aggregate_id"),
                    jsonMapper.readTree(row.getString("payload"))),
            event.id());
    then(actual).isEqualTo(expected);
  }

  record StoredEvent(
      UUID id, String eventType, String aggregateType, String aggregateId, JsonNode payload) {}
}
