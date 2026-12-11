package org.sanmibuh.ddd.adapter;

import java.util.function.Predicate;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.sanmibuh.ddd.domain.NoSubscribersRequired;

@RequiredArgsConstructor
final class EventSubscriptionValidator {

  private final Predicate<Class<? extends DomainEvent>> hasSubscribers;

  void validate(final DomainEvent event) {
    if (!hasSubscribers.test(event.getClass())
        && !event.getClass().isAnnotationPresent(NoSubscribersRequired.class)) {
      throw new IllegalStateException("No handler registered for: " + event.getClass().getName());
    }
  }
}
