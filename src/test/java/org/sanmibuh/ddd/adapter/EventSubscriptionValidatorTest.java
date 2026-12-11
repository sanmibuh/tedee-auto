package org.sanmibuh.ddd.adapter;

import static org.assertj.core.api.BDDAssertions.thenThrownBy;

import org.junit.jupiter.api.Test;
import org.sanmibuh.ddd.domain.DomainEvent;

class EventSubscriptionValidatorTest {

  private final EventSubscriptionValidator sut = new EventSubscriptionValidator(eventType -> false);

  @Test
  void should_rejectEvent_whenRequiredSubscriberIsMissing() {
    thenThrownBy(() -> sut.validate(new StubEvent()))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining(StubEvent.class.getName());
  }

  record StubEvent() implements DomainEvent {}
}
