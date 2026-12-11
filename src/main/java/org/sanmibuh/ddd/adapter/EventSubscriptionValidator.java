package org.sanmibuh.ddd.adapter;

import java.util.function.Predicate;
import org.sanmibuh.ddd.domain.DomainEvent;

final class EventSubscriptionValidator {

  EventSubscriptionValidator(final Predicate<Class<? extends DomainEvent>> hasSubscribers) {
    // No-op
  }

  void validate(final DomainEvent event) {
    // No-op
  }
}
