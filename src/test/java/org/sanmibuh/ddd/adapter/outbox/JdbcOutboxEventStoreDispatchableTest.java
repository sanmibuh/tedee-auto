package org.sanmibuh.ddd.adapter.outbox;

import static org.assertj.core.api.BDDAssertions.then;

import com.mickaelb.api.AssertHibernateSQLCount;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.sanmibuh.framework.persistence.RepositoryTest;
import org.sanmibuh.tedee.TedeeAutomationApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;

@RepositoryTest
@ContextConfiguration(classes = TedeeAutomationApplication.class)
@Import(JdbcOutboxEventStore.class)
class JdbcOutboxEventStoreDispatchableTest {

  private static final Instant NOW = Instant.parse("2026-12-20T12:34:56Z");
  private static final int LIMIT = 10;

  @Autowired OutboxEventStore sut;

  @Test
  @AssertHibernateSQLCount
  void should_returnOnlyFirstEvent_whenAggregateHasSeveralPendingEvents() {
    final var aggregateId = UUID.randomUUID().toString();
    final var first = envelope("first");
    final var second = envelope("second");
    sut.append("StubAggregate", aggregateId, List.of(first, second));

    final var actual =
        sut.findDispatchable(NOW, LIMIT).stream()
            .filter(event -> event.aggregateId().equals(aggregateId))
            .map(PendingEvent::id)
            .toList();

    then(actual).containsExactly(first.id());
  }

  private static EventEnvelope envelope(final String name) {
    return new EventEnvelope(
        UUID.randomUUID(), "StubEvent.Occurred", "{\"name\": \"" + name + "\"}");
  }
}
