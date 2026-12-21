package org.sanmibuh.ddd.adapter.outbox;

import com.mickaelb.api.AssertHibernateSQLCount;
import java.sql.Connection;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import lombok.SneakyThrows;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.h2.api.Trigger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.sanmibuh.framework.persistence.RepositoryTest;
import org.sanmibuh.tedee.TedeeAutomationApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(SoftAssertionsExtension.class)
@RepositoryTest
@ContextConfiguration(classes = TedeeAutomationApplication.class)
@Import(JdbcOutboxEventStore.class)
class JdbcOutboxEventStoreArchiveRaceTest {

  private static final ConcurrentHashMap<UUID, Integer> TRIGGER_DELETIONS =
      new ConcurrentHashMap<>();

  @Autowired OutboxEventStore sut;
  @Autowired JdbcTemplate jdbcTemplate;
  @Autowired PlatformTransactionManager transactionManager;
  @InjectSoftAssertions BDDSoftAssertions softly;

  @Test
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  @AssertHibernateSQLCount
  void should_rollbackArchive_whenPendingEventDisappearsAfterCopy() {
    final var event =
        new EventEnvelope(
            UUID.randomUUID(),
            "StubEvent.Occurred",
            """
            {"value": 1}
            """);
    final var aggregateId = UUID.randomUUID().toString();
    final var triggerName = "archive_race_" + UUID.randomUUID().toString().replace("-", "");
    final var transaction = new TransactionTemplate(transactionManager);
    jdbcTemplate.execute(
        "CREATE TRIGGER %s AFTER INSERT ON outbox_archive FOR EACH ROW CALL \"%s\""
            .formatted(triggerName, DeletePendingTrigger.class.getName()));
    TRIGGER_DELETIONS.put(event.id(), 0);

    try {
      transaction.executeWithoutResult(
          status -> sut.append("StubAggregate", aggregateId, List.of(event)));

      softly
          .thenThrownBy(() -> transaction.executeWithoutResult(status -> sut.archive(event.id())))
          .isInstanceOf(IllegalStateException.class)
          .hasMessageContaining(event.id().toString());

      softly.then(TRIGGER_DELETIONS.get(event.id())).isEqualTo(1);
      final var actual =
          jdbcTemplate.queryForList(
              """
              SELECT 'pending' FROM outbox_pending WHERE event_id = ?
              UNION ALL
              SELECT 'archive' FROM outbox_archive WHERE event_id = ?
              """,
              String.class,
              event.id(),
              event.id());
      softly.then(actual).containsExactly("pending");
    } finally {
      TRIGGER_DELETIONS.remove(event.id());
      jdbcTemplate.execute("DROP TRIGGER " + triggerName);
      jdbcTemplate.update("DELETE FROM outbox_archive WHERE event_id = ?", event.id());
      jdbcTemplate.update("DELETE FROM outbox_pending WHERE event_id = ?", event.id());
      jdbcTemplate.update(
          "DELETE FROM outbox_sequence WHERE aggregate_type = ? AND aggregate_id = ?",
          "StubAggregate",
          aggregateId);
    }
  }

  public static final class DeletePendingTrigger implements Trigger {

    @Override
    @SneakyThrows
    public void fire(final Connection connection, final Object[] oldRow, final Object[] newRow) {
      final var eventId = (UUID) newRow[0];
      if (TRIGGER_DELETIONS.containsKey(eventId)) {
        try (final var statement =
            connection.prepareStatement("DELETE FROM outbox_pending WHERE event_id = ?")) {
          statement.setObject(1, eventId);
          TRIGGER_DELETIONS.put(eventId, statement.executeUpdate());
        }
      }
    }
  }
}
