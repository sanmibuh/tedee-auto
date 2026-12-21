package org.sanmibuh.ddd.adapter.outbox;

import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;

import com.mickaelb.api.AssertHibernateSQLCount;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.sanmibuh.framework.persistence.RepositoryTest;
import org.sanmibuh.tedee.TedeeAutomationApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(SoftAssertionsExtension.class)
@RepositoryTest
@ContextConfiguration(classes = TedeeAutomationApplication.class)
@Import(JdbcOutboxEventStore.class)
class JdbcOutboxEventStoreTest {

  private static final int MAX_ERROR_LENGTH = 1024;

  @InjectSoftAssertions BDDSoftAssertions softly;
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

  @Test
  @AssertHibernateSQLCount
  void should_recordCreationTime_whenEventIsPublished() {
    final var event =
        new EventEnvelope(
            UUID.randomUUID(),
            "StubEvent.Occurred",
            """
            {"value": 1}
            """);
    final var before = Instant.now().minusSeconds(1);

    sut.append("StubAggregate", "42", List.of(event));

    final var actual =
        jdbcTemplate.queryForList(
            "SELECT created_at FROM outbox_pending WHERE event_id = ?",
            OffsetDateTime.class,
            event.id());
    final var after = Instant.now().plusSeconds(1);
    then(actual)
        .singleElement()
        .satisfies(createdAt -> then(createdAt.toInstant()).isBetween(before, after));
  }

  @Test
  @AssertHibernateSQLCount
  void should_initializeRetryState_whenEventIsPublished() {
    final var event =
        new EventEnvelope(
            UUID.randomUUID(),
            "StubEvent.Occurred",
            """
            {"value": 1}
            """);

    sut.append("StubAggregate", "42", List.of(event));

    final var actual =
        jdbcTemplate.queryForList(
            """
            SELECT event_id FROM outbox_pending
            WHERE event_id = ? AND attempt_count = 0
              AND last_attempt_at IS NULL AND next_attempt_at IS NULL AND last_error IS NULL
            """,
            UUID.class,
            event.id());
    then(actual).containsExactly(event.id());
  }

  @Test
  @AssertHibernateSQLCount
  void should_enforceErrorLength_whenUpdatingPendingEvent() {
    final var event =
        new EventEnvelope(
            UUID.randomUUID(),
            "StubEvent.Occurred",
            """
            {"value": 1}
            """);
    final var expected = "x".repeat(MAX_ERROR_LENGTH);
    sut.append("StubAggregate", "42", List.of(event));

    jdbcTemplate.update(
        "UPDATE outbox_pending SET last_error = ? WHERE event_id = ?", expected, event.id());

    final var actual =
        jdbcTemplate.queryForList(
            "SELECT last_error FROM outbox_pending WHERE event_id = ?", String.class, event.id());
    softly.then(actual).containsExactly(expected);
    softly
        .thenThrownBy(() ->
            jdbcTemplate.update(
                "UPDATE outbox_pending SET last_error = ? WHERE event_id = ?",
                expected + "x",
                event.id()))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  @AssertHibernateSQLCount
  void should_assignPositionsInOrder_whenPublishingMultipleEvents() {
    final var first =
        new EventEnvelope(
            UUID.randomUUID(),
            "StubEvent.First",
            """
            {"value": 1}
            """);
    final var second =
        new EventEnvelope(
            UUID.randomUUID(),
            "StubEvent.Second",
            """
            {"value": 2}
            """);
    final var aggregateId = UUID.randomUUID().toString();
    final var expected =
        List.of(new PositionedEvent(first.id(), 1), new PositionedEvent(second.id(), 2));

    sut.append("StubAggregate", aggregateId, List.of(first, second));

    final var actual =
        jdbcTemplate.query(
            """
            SELECT event_id, aggregate_position FROM outbox_pending
            WHERE aggregate_type = ? AND aggregate_id = ? ORDER BY aggregate_position
            """,
            (row, rowNumber) ->
                new PositionedEvent(
                    row.getObject("event_id", UUID.class), row.getLong("aggregate_position")),
            "StubAggregate",
            aggregateId);
    then(actual).isEqualTo(expected);
  }

  record StoredEvent(
      UUID id, String eventType, String aggregateType, String aggregateId, JsonNode payload) {}

  record PositionedEvent(UUID id, long position) {}
}
