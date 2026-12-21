package org.sanmibuh.ddd.adapter.outbox;

import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.InstanceOfAssertFactories.STRING;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isA;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import nl.altindag.log.LogCaptor;
import org.junit.jupiter.api.Test;
import org.sanmibuh.ddd.adapter.EventSubscriberResolver;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.sanmibuh.ddd.domain.EventMetadata;
import org.sanmibuh.ddd.domain.NoSubscribersRequired;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.databind.json.JsonMapper;

class OutboxDispatcherTest {

  private static final EventMetadata METADATA =
      new EventMetadata(UUID.randomUUID(), Instant.parse("2026-12-11T10:15:30Z"), "tester");
  private static final StubEventOccurred EVENT = new StubEventOccurred(METADATA, 42, "Front door");

  private static final Instant NOW = Instant.parse("2026-12-21T10:00:00Z");
  private static final Duration RETRY_DELAY = Duration.ofSeconds(30);

  private static final IllegalStateException FAILURE = new IllegalStateException("handler failed");

  private final OutboxEventStore store = mock(OutboxEventStore.class);
  private final EventPayloadMapper payloadMapper =
      new EventPayloadMapper(JsonMapper.builder().build());
  private final StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();
  private final RecordingHandler handler = new RecordingHandler();
  private final OutboxDispatcher sut =
      new OutboxDispatcher(
          store,
          new EventTypeResolver(
              List.<Class<? extends DomainEvent<?>>>of(
                  StubEventOccurred.class, OptedOutOccurred.class)),
          payloadMapper,
          new EventSubscriberResolver(beanFactory),
          TransactionOperations.withoutTransaction(),
          Clock.fixed(NOW, ZoneOffset.UTC),
          RETRY_DELAY);

  @Test
  void should_deliverEventToHandler_whenHandlerIsRegistered() {
    beanFactory.addBean("handler", handler);

    sut.dispatch(pending());

    then(handler.handled).containsExactly(EVENT);
  }

  @Test
  void should_archiveEvent_whenAllHandlersSucceed() {
    beanFactory.addBean("handler", handler);
    final var pending = pending();

    sut.dispatch(pending);

    verify(store).archive(pending.id());
  }

  @Test
  void should_keepEventPending_whenHandlerFails() {
    beanFactory.addBean("handler", new FailingHandler(FAILURE));
    final var pending = pending();

    sut.dispatch(pending);

    verify(store, never()).archive(pending.id());
  }

  @Test
  void should_recordAttempt_whenHandlerFails() {
    beanFactory.addBean("handler", new FailingHandler(FAILURE));
    final var pending = pending();

    sut.dispatch(pending);

    verify(store).recordAttempt(pending.id(), NOW);
  }

  @Test
  void should_recordFailureWithBackoff_whenHandlerFails() {
    beanFactory.addBean("handler", new FailingHandler(FAILURE));
    final var pending = pending();

    sut.dispatch(pending);

    verify(store).recordFailure(pending.id(), NOW.plus(RETRY_DELAY), FAILURE);
  }

  @Test
  void should_logWarningWithStackTrace_whenHandlerFails() {
    beanFactory.addBean("handler", new FailingHandler(FAILURE));
    final var pending = pending();

    try (final var logCaptor = LogCaptor.forClass(OutboxDispatcher.class)) {
      sut.dispatch(pending);

      then(logCaptor.getLogEvents())
          .singleElement()
          .satisfies(logEvent -> {
            then(logEvent.getFormattedMessage())
                .contains(pending.id().toString())
                .contains(pending.eventType());
            then(logEvent.getThrowable()).containsSame(FAILURE);
          });
    }
  }

  @Test
  void should_keepEventPending_whenNoHandlerIsRegistered() {
    final var pending = pending();

    sut.dispatch(pending);

    verify(store, never()).archive(pending.id());
  }

  @Test
  void should_recordFailure_whenNoHandlerIsRegistered() {
    final var pending = pending();

    sut.dispatch(pending);

    verify(store)
        .recordFailure(
            eq(pending.id()), eq(NOW.plus(RETRY_DELAY)), isA(MissingEventHandlerException.class));
  }

  @Test
  void should_logError_whenNoHandlerIsRegistered() {
    final var pending = pending();

    try (final var logCaptor = LogCaptor.forClass(OutboxDispatcher.class)) {
      sut.dispatch(pending);

      then(logCaptor.getErrorLogs())
          .singleElement(STRING)
          .contains(pending.id().toString())
          .contains(pending.eventType());
    }
  }

  @Test
  void should_archiveEvent_whenNoHandlerIsRegisteredButNoneIsRequired() {
    final var pending = pending(new OptedOutOccurred(METADATA, 42));

    sut.dispatch(pending);

    verify(store).archive(pending.id());
  }

  @Test
  void should_logError_whenEventTypeIsUnknown() {
    final var pending =
        new PendingEvent(UUID.randomUUID(), "StubAggregate", "42", 1, "Stub.Unknown", "{}");

    try (final var logCaptor = LogCaptor.forClass(OutboxDispatcher.class)) {
      sut.dispatch(pending);

      then(logCaptor.getErrorLogs())
          .singleElement(STRING)
          .contains(pending.id().toString())
          .contains("Stub.Unknown");
    }
  }

  private PendingEvent pending() {
    return pending(EVENT);
  }

  private PendingEvent pending(final DomainEvent<?> event) {
    return new PendingEvent(
        UUID.randomUUID(),
        "StubAggregate",
        "42",
        1,
        EventTypeResolver.identifierOf(event),
        payloadMapper.write(event));
  }

  interface StubEvent extends DomainEvent<Integer> {}

  record StubEventOccurred(EventMetadata metadata, Integer aggregateId, String name)
      implements StubEvent {}

  @NoSubscribersRequired
  record OptedOutOccurred(EventMetadata metadata, Integer aggregateId) implements StubEvent {}

  record FailingHandler(RuntimeException failure) implements DomainEventHandler<StubEventOccurred> {

    @Override
    public void handle(final StubEventOccurred event) {
      throw failure;
    }
  }

  static final class RecordingHandler implements DomainEventHandler<StubEventOccurred> {

    private final List<StubEventOccurred> handled = new ArrayList<>();

    @Override
    public void handle(final StubEventOccurred event) {
      handled.add(event);
    }
  }
}
