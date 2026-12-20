package org.sanmibuh.ddd.adapter;

import static org.assertj.core.api.BDDAssertions.then;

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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@RepositoryTest
@ContextConfiguration(classes = TedeeAutomationApplication.class)
@Import(JdbcOutboxEventStore.class)
class JdbcOutboxEventStoreArchiveTest {

  @Autowired OutboxEventStore sut;
  @Autowired JdbcTemplate jdbcTemplate;
  private final JsonMapper jsonMapper = JsonMapper.builder().build();

  @Test
  @AssertHibernateSQLCount
  void should_moveEventToArchive_whenDeliverySucceeds() {
    final var event =
        new EventEnvelope(
            UUID.randomUUID(),
            "StubEvent.Occurred",
            """
            {"value": 1}
            """);
    final var expected =
        new StoredEvent(
            "archive",
            event.id(),
            event.eventType(),
            "StubAggregate",
            "42",
            1,
            jsonMapper.readTree(event.payload()));
    sut.append("StubAggregate", "42", List.of(event));

    sut.archive(event.id());

    final var actual =
        jdbcTemplate.query(
            """
            SELECT 'pending' AS storage, event_id, event_type, aggregate_type, aggregate_id,
                   aggregate_position, payload FROM outbox_pending WHERE event_id = ?
            UNION ALL
            SELECT 'archive' AS storage, event_id, event_type, aggregate_type, aggregate_id,
                   aggregate_position, payload FROM outbox_archive WHERE event_id = ?
            """,
            (row, rowNumber) ->
                new StoredEvent(
                    row.getString("storage"),
                    row.getObject("event_id", UUID.class),
                    row.getString("event_type"),
                    row.getString("aggregate_type"),
                    row.getString("aggregate_id"),
                    row.getLong("aggregate_position"),
                    jsonMapper.readTree(row.getString("payload"))),
            event.id(),
            event.id());
    then(actual).containsExactly(expected);
  }

  record StoredEvent(
      String storage,
      UUID id,
      String eventType,
      String aggregateType,
      String aggregateId,
      long position,
      JsonNode payload) {}
}
