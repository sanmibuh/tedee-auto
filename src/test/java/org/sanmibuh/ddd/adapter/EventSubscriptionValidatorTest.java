package org.sanmibuh.ddd.adapter;

import static org.assertj.core.api.BDDAssertions.thenCode;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;

import org.junit.jupiter.api.Test;
import org.sanmibuh.ddd.TestDomainEvent;
import org.sanmibuh.ddd.domain.NoSubscribersRequired;

class EventSubscriptionValidatorTest {

  @Test
  void should_rejectEvent_whenRequiredSubscriberIsMissing() {
    final var sut = new EventSubscriptionValidator(eventType -> false);

    thenThrownBy(() -> sut.validate(new StubEvent()))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining(StubEvent.class.getName());
  }

  @Test
  void should_acceptEvent_whenRequiredSubscriberExists() {
    final var sut = new EventSubscriptionValidator(eventType -> true);

    thenCode(() -> sut.validate(new StubEvent())).doesNotThrowAnyException();
  }

  @Test
  void should_acceptEvent_whenSubscribersAreNotRequired() {
    final var sut = new EventSubscriptionValidator(eventType -> false);

    thenCode(() -> sut.validate(new OptedOutEvent())).doesNotThrowAnyException();
  }

  record StubEvent() implements TestDomainEvent {}

  @NoSubscribersRequired
  record OptedOutEvent() implements TestDomainEvent {}
}
