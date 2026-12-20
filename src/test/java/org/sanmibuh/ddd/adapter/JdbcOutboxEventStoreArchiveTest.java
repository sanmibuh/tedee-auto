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

@RepositoryTest
@ContextConfiguration(classes = TedeeAutomationApplication.class)
@Import(JdbcOutboxEventStore.class)
class JdbcOutboxEventStoreArchiveTest {

  @Autowired OutboxEventStore sut;
  @Autowired JdbcTemplate jdbcTemplate;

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
    sut.append("StubAggregate", "42", List.of(event));

    sut.archive(event.id());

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
    then(actual).containsExactly("archive");
  }
}
