package org.sanmibuh.ddd.adapter.outbox;

import static org.assertj.core.api.BDDAssertions.then;

import com.mickaelb.api.AssertHibernateSQLCount;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Nested;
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

  @Nested
  class FindDispatchable {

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

    @Test
    @AssertHibernateSQLCount
    void should_returnNoEventOfAggregate_whenHeadEventIsInBackoff() {
      final var aggregateId = UUID.randomUUID().toString();
      final var first = envelope("first");
      sut.append("StubAggregate", aggregateId, List.of(first, envelope("second")));
      sut.recordFailure(first.id(), NOW.plusSeconds(60), new IllegalStateException("failed"));

      final var actual = dispatchableIds(aggregateId);

      then(actual).isEmpty();
    }

    @Test
    @AssertHibernateSQLCount
    void should_returnHeadEvent_whenBackoffHasElapsed() {
      final var aggregateId = UUID.randomUUID().toString();
      final var first = envelope("first");
      sut.append("StubAggregate", aggregateId, List.of(first, envelope("second")));
      sut.recordFailure(first.id(), NOW, new IllegalStateException("failed"));

      final var actual = dispatchableIds(aggregateId);

      then(actual).containsExactly(first.id());
    }

    @Test
    @AssertHibernateSQLCount
    void should_returnEventsOfOtherAggregates_whenOneAggregateIsInBackoff() {
      final var blockedAggregateId = UUID.randomUUID().toString();
      final var freeAggregateId = UUID.randomUUID().toString();
      final var blocked = envelope("blocked");
      final var free = envelope("free");
      sut.append("StubAggregate", blockedAggregateId, List.of(blocked));
      sut.append("StubAggregate", freeAggregateId, List.of(free));
      sut.recordFailure(blocked.id(), NOW.plusSeconds(60), new IllegalStateException("failed"));

      final var actual = dispatchableIds(blockedAggregateId, freeAggregateId);

      then(actual).containsExactly(free.id());
    }

    @Test
    @AssertHibernateSQLCount
    void should_returnLeastRecentlyAttemptedAggregate_whenAnOlderHeadKeepsFailing() {
      final var failingId = UUID.randomUUID().toString();
      final var healthyId = UUID.randomUUID().toString();
      final var failing = envelope("failing");
      sut.append("StubAggregate", failingId, List.of(failing));
      sut.append("StubAggregate", healthyId, List.of(envelope("healthy")));
      sut.recordAttempt(failing.id(), NOW);
      sut.recordFailure(failing.id(), NOW, new IllegalStateException("failed"));

      final var actual = sut.findDispatchable(NOW, 1);

      then(actual).extracting(PendingEvent::aggregateId).containsExactly(healthyId);
    }

    @Test
    @AssertHibernateSQLCount
    void should_limitReturnedEvents_whenMoreAggregatesAreDispatchableThanLimit() {
      for (var index = 0; index < 3; index++) {
        sut.append("StubAggregate", UUID.randomUUID().toString(), List.of(envelope("event")));
      }

      final var actual = sut.findDispatchable(NOW, 2);

      then(actual).hasSize(2);
    }

    private List<UUID> dispatchableIds(final String... aggregateIds) {
      final var wanted = List.of(aggregateIds);
      return sut.findDispatchable(NOW, LIMIT).stream()
          .filter(event -> wanted.contains(event.aggregateId()))
          .map(PendingEvent::id)
          .toList();
    }
  }

  @Nested
  class FindHead {

    @Test
    @AssertHibernateSQLCount
    void should_returnFirstEvent_whenFindingHeadOfAggregate() {
      final var aggregateId = UUID.randomUUID().toString();
      final var first = envelope("first");
      sut.append("StubAggregate", aggregateId, List.of(first, envelope("second")));

      final var actual = sut.findHead("StubAggregate", aggregateId, NOW);

      then(actual).map(PendingEvent::id).contains(first.id());
    }

    @Test
    @AssertHibernateSQLCount
    void should_returnNothing_whenHeadOfAggregateIsInBackoff() {
      final var aggregateId = UUID.randomUUID().toString();
      final var first = envelope("first");
      sut.append("StubAggregate", aggregateId, List.of(first));
      sut.recordFailure(first.id(), NOW.plusSeconds(60), new IllegalStateException("failed"));

      final var actual = sut.findHead("StubAggregate", aggregateId, NOW);

      then(actual).isEmpty();
    }

    @Test
    @AssertHibernateSQLCount
    void should_returnNothing_whenAggregateHasNoPendingEvents() {
      final var actual = sut.findHead("StubAggregate", UUID.randomUUID().toString(), NOW);

      then(actual).isEmpty();
    }
  }

  private static EventEnvelope envelope(final String name) {
    return new EventEnvelope(
        UUID.randomUUID(),
        "StubEvent.Occurred",
        """
        {"name": "%s"}
        """
            .formatted(name));
  }
}
