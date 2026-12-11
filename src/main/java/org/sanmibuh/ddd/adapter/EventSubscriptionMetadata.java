package org.sanmibuh.ddd.adapter;

import org.sanmibuh.ddd.domain.DomainEvent;
import org.springframework.beans.factory.ListableBeanFactory;

final class EventSubscriptionMetadata {

  EventSubscriptionMetadata(final ListableBeanFactory beanFactory) {
    // No-op
  }

  boolean hasSubscribers(final Class<? extends DomainEvent> eventType) {
    return false;
  }
}
