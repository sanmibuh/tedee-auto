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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.sanmibuh.framework.persistence.RepositoryTest;
import org.sanmibuh.tedee.TedeeAutomationApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(SoftAssertionsExtension.class)
@RepositoryTest
@ContextConfiguration(classes = TedeeAutomationApplication.class)
@Import(JdbcOutboxEventStore.class)
class JdbcOutboxEventStoreArchiveTest {

  @Autowired OutboxEventStore sut;
  @Autowired JdbcTemplate jdbcTemplate;
  @Autowired PlatformTransactionManager transactionManager;
  @InjectSoftAssertions BDDSoftAssertions softly;
  private final JsonMapper jsonMapper = JsonMapper.builder().build();

  @Test
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  @AssertHibernateSQLCount
  void should_rejectArchiving_whenNoTransactionIsActive() {
    final var eventId = UUID.randomUUID();

    thenThrownBy(() -> sut.archive(eventId))
        .isInstanceOf(IllegalTransactionStateException.class)
        .hasMessageContaining("transaction");
  }

  @Test
  @AssertHibernateSQLCount
  void should_moveEventToArchive_whenDeliverySucceeds() {
    final var event = stubEvent();
    final var createdAt = OffsetDateTime.parse("2020-01-02T03:04:05Z");
    final var lastAttemptAt = OffsetDateTime.parse("2020-01-03T03:04:05Z");
    final var attemptCount = 3;
    final var lastError = "E".repeat(1024);
    final var expected =
        new StoredEvent(
            "archive",
            event.id(),
            event.eventType(),
            "StubAggregate",
            "42",
            1,
            jsonMapper.readTree(event.payload()),
            createdAt,
            attemptCount,
            lastAttemptAt,
            lastError);
    sut.append("StubAggregate", "42", List.of(event));
    jdbcTemplate.update(
        """
        UPDATE outbox_pending SET created_at = ?, attempt_count = ?, last_attempt_at = ?, last_error = ?
        WHERE event_id = ?
        """,
        createdAt,
        attemptCount,
        lastAttemptAt,
        lastError,
        event.id());

    sut.archive(event.id());

    final var actual =
        jdbcTemplate.query(
            """
            SELECT 'pending' AS storage, event_id, event_type, aggregate_type, aggregate_id,
                   aggregate_position, payload, created_at, attempt_count, last_attempt_at, last_error
            FROM outbox_pending WHERE event_id = ?
            UNION ALL
            SELECT 'archive' AS storage, event_id, event_type, aggregate_type, aggregate_id,
                   aggregate_position, payload, created_at, attempt_count, last_attempt_at, last_error
            FROM outbox_archive WHERE event_id = ?
            """,
            (row, rowNumber) ->
                new StoredEvent(
                    row.getString("storage"),
                    row.getObject("event_id", UUID.class),
                    row.getString("event_type"),
                    row.getString("aggregate_type"),
                    row.getString("aggregate_id"),
                    row.getLong("aggregate_position"),
                    jsonMapper.readTree(row.getString("payload")),
                    row.getObject("created_at", OffsetDateTime.class),
                    row.getInt("attempt_count"),
                    row.getObject("last_attempt_at", OffsetDateTime.class),
                    row.getString("last_error")),
            event.id(),
            event.id());
    then(actual).containsExactly(expected);
  }

  @Test
  @AssertHibernateSQLCount
  void should_recordArchiveTime_whenDeliverySucceeds() {
    final var event = stubEvent();
    sut.append("StubAggregate", "42", List.of(event));
    jdbcTemplate.update(
        "UPDATE outbox_pending SET created_at = ? WHERE event_id = ?",
        OffsetDateTime.parse("2020-01-02T03:04:05Z"),
        event.id());
    final var before = Instant.now().minusSeconds(1);

    sut.archive(event.id());

    final var actual =
        jdbcTemplate.queryForList(
            "SELECT archived_at FROM outbox_archive WHERE event_id = ?",
            OffsetDateTime.class,
            event.id());
    final var after = Instant.now().plusSeconds(1);
    then(actual)
        .singleElement()
        .satisfies(archivedAt -> then(archivedAt.toInstant()).isBetween(before, after));
  }

  @ParameterizedTest
  @ValueSource(strings = {"outbox_pending", "outbox_archive"})
  @AssertHibernateSQLCount
  void should_rejectNegativeAttemptCount_whenUpdatingStoredEvent(final String table) {
    final var event = stubEvent();
    sut.append("StubAggregate", "42", List.of(event));
    if (table.equals("outbox_archive")) {
      sut.archive(event.id());
    }

    thenThrownBy(() ->
            jdbcTemplate.update(
                "UPDATE " + table + " SET attempt_count = -1 WHERE event_id = ?", event.id()))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  @AssertHibernateSQLCount
  void should_restorePendingEvent_whenArchiveTransactionRollsBack() {
    final var event = stubEvent();
    final var aggregateId = UUID.randomUUID().toString();
    final var transaction = new TransactionTemplate(transactionManager);

    try {
      transaction.executeWithoutResult(
          status -> sut.append("StubAggregate", aggregateId, List.of(event)));

      transaction.executeWithoutResult(status -> {
        sut.archive(event.id());
        softly.then(eventLocations(event.id())).containsExactly("archive");
        status.setRollbackOnly();
      });

      final var actual = eventLocations(event.id());
      softly.then(actual).containsExactly("pending");
    } finally {
      jdbcTemplate.update("DELETE FROM outbox_archive WHERE event_id = ?", event.id());
      jdbcTemplate.update("DELETE FROM outbox_pending WHERE event_id = ?", event.id());
      jdbcTemplate.update(
          "DELETE FROM outbox_sequence WHERE aggregate_type = ? AND aggregate_id = ?",
          "StubAggregate",
          aggregateId);
    }
  }

  @Test
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  @AssertHibernateSQLCount
  void should_restorePendingEvent_whenPendingDeleteViolatesForeignKey() {
    final var event = stubEvent();
    final var aggregateId = UUID.randomUUID().toString();
    final var referenceTable =
        "archive_test_reference_" + UUID.randomUUID().toString().replace("-", "");
    final var transaction = new TransactionTemplate(transactionManager);
    jdbcTemplate.execute(
        "CREATE TABLE %s (event_id UUID REFERENCES outbox_pending(event_id))"
            .formatted(referenceTable));

    try {
      transaction.executeWithoutResult(status -> {
        sut.append("StubAggregate", aggregateId, List.of(event));
        jdbcTemplate.update("INSERT INTO " + referenceTable + " (event_id) VALUES (?)", event.id());
      });

      softly
          .thenThrownBy(() ->
              transaction.executeWithoutResult(status -> {
                try {
                  sut.archive(event.id());
                } catch (final DataIntegrityViolationException exception) {
                  softly
                      .then(eventLocations(event.id()))
                      .containsExactlyInAnyOrder("pending", "archive");
                  throw exception;
                }
              }))
          .isInstanceOf(DataIntegrityViolationException.class)
          .hasMessageContaining("DELETE FROM outbox_pending");

      final var actual = eventLocations(event.id());
      softly.then(actual).containsExactly("pending");
    } finally {
      jdbcTemplate.execute("DROP TABLE " + referenceTable);
      jdbcTemplate.update("DELETE FROM outbox_archive WHERE event_id = ?", event.id());
      jdbcTemplate.update("DELETE FROM outbox_pending WHERE event_id = ?", event.id());
      jdbcTemplate.update(
          "DELETE FROM outbox_sequence WHERE aggregate_type = ? AND aggregate_id = ?",
          "StubAggregate",
          aggregateId);
    }
  }

  @Test
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  @AssertHibernateSQLCount
  void should_continuePositions_whenArchivedEventIsPurged() {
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
    final var transaction = new TransactionTemplate(transactionManager);

    try {
      transaction.executeWithoutResult(
          status -> sut.append("StubAggregate", aggregateId, List.of(first)));
      transaction.executeWithoutResult(status -> sut.archive(first.id()));
      softly
          .then(jdbcTemplate.update("DELETE FROM outbox_archive WHERE event_id = ?", first.id()))
          .isEqualTo(1);

      transaction.executeWithoutResult(
          status -> sut.append("StubAggregate", aggregateId, List.of(second)));

      final var actual =
          jdbcTemplate.queryForList(
              "SELECT aggregate_position FROM outbox_pending WHERE event_id = ?",
              Long.class,
              second.id());
      softly.then(actual).containsExactly(2L);
    } finally {
      jdbcTemplate.update("DELETE FROM outbox_archive WHERE event_id = ?", first.id());
      jdbcTemplate.update(
          "DELETE FROM outbox_pending WHERE event_id IN (?, ?)", first.id(), second.id());
      jdbcTemplate.update(
          "DELETE FROM outbox_sequence WHERE aggregate_type = ? AND aggregate_id = ?",
          "StubAggregate",
          aggregateId);
    }
  }

  private static EventEnvelope stubEvent() {
    return new EventEnvelope(
        UUID.randomUUID(),
        "StubEvent.Occurred",
        """
        {"value": 1}
        """);
  }

  private List<String> eventLocations(final UUID eventId) {
    return jdbcTemplate.queryForList(
        """
        SELECT 'pending' FROM outbox_pending WHERE event_id = ?
        UNION ALL
        SELECT 'archive' FROM outbox_archive WHERE event_id = ?
        """,
        String.class,
        eventId,
        eventId);
  }

  record StoredEvent(
      String storage,
      UUID id,
      String eventType,
      String aggregateType,
      String aggregateId,
      long position,
      JsonNode payload,
      OffsetDateTime createdAt,
      int attemptCount,
      OffsetDateTime lastAttemptAt,
      String lastError) {}
}
