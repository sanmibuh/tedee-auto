package org.sanmibuh.ddd.adapter.outbox;

import static org.assertj.core.api.BDDAssertions.then;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.sanmibuh.ddd.domain.EventMetadata;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.predicate.RuntimeHintsPredicates;

class DomainEventRuntimeHintsTest {

  private final DomainEventRuntimeHints sut =
      new DomainEventRuntimeHints(List.of(StubEventOccurred.class));

  @Test
  void should_registerEventForBinding_whenCalled() {
    final var hints = new RuntimeHints();

    sut.registerHints(hints, getClass().getClassLoader());

    then(RuntimeHintsPredicates.reflection()
            .onConstructorInvocation(StubEventOccurred.class.getDeclaredConstructors()[0])
            .test(hints))
        .isTrue();
  }

  interface StubEvent extends DomainEvent<Integer> {}

  record StubEventOccurred(EventMetadata metadata, Integer aggregateId) implements StubEvent {}
}
