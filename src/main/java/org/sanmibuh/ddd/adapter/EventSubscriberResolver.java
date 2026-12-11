package org.sanmibuh.ddd.adapter;

import java.util.List;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.springframework.beans.factory.ListableBeanFactory;

final class EventSubscriberResolver {

  EventSubscriberResolver(final ListableBeanFactory beanFactory) {
    // No-op
  }

  List<DomainEventHandler<?>> handlersFor(final Class<? extends DomainEvent> eventType) {
    return List.of();
  }
}
