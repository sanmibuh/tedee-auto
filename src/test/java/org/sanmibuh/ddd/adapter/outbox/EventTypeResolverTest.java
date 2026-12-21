package org.sanmibuh.ddd.adapter.outbox;

import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.sanmibuh.ddd.domain.EventMetadata;

class EventTypeResolverTest {

  @Test
  void should_resolveEventClass_whenIdentifierIsRegistered() {
    final var sut = new EventTypeResolver(List.of(StubEventOccurred.class));

    then(sut.resolve("StubEvent.StubEventOccurred")).isEqualTo(StubEventOccurred.class);
  }

  @Test
  void should_throwException_whenIdentifierIsUnknown() {
    final var sut = new EventTypeResolver(List.of(StubEventOccurred.class));

    thenThrownBy(() -> sut.resolve("StubEvent.OtherEvent"))
        .isInstanceOf(UnknownEventTypeException.class)
        .hasMessageContaining("StubEvent.OtherEvent");
  }

  @Test
  void should_throwException_whenTwoEventsShareIdentifier() {
    thenThrownBy(() ->
            new EventTypeResolver(
                List.of(FirstFamily.StubEventOccurred.class, SecondFamily.StubEventOccurred.class)))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("Duplicate domain event identifier");
  }

  @Test
  void should_throwException_whenEventHasNoMarker() {
    thenThrownBy(() -> new EventTypeResolver(List.of(MarkerlessEvent.class)))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("must implement exactly one aggregate event marker");
  }

  @Test
  void should_throwException_whenEventHasMultipleMarkers() {
    thenThrownBy(() -> new EventTypeResolver(List.of(DoubleMarkerEvent.class)))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("must implement exactly one aggregate event marker");
  }

  interface StubEvent extends DomainEvent<Integer> {}

  interface OtherStubEvent extends DomainEvent<Integer> {}

  record StubEventOccurred(EventMetadata metadata, Integer aggregateId) implements StubEvent {}

  record DoubleMarkerEvent(EventMetadata metadata, Integer aggregateId)
      implements StubEvent, OtherStubEvent {}

  record MarkerlessEvent(EventMetadata metadata, Integer aggregateId)
      implements DomainEvent<Integer> {}

  static final class FirstFamily {

    interface StubEvent extends DomainEvent<Integer> {}

    record StubEventOccurred(EventMetadata metadata, Integer aggregateId) implements StubEvent {}
  }

  static final class SecondFamily {

    interface StubEvent extends DomainEvent<Integer> {}

    record StubEventOccurred(EventMetadata metadata, Integer aggregateId) implements StubEvent {}
  }
}
