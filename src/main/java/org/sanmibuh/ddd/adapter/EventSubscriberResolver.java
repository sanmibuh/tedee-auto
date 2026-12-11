package org.sanmibuh.ddd.adapter;

import java.util.Arrays;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.springframework.beans.factory.ListableBeanFactory;

@RequiredArgsConstructor
final class EventSubscriberResolver {

  private final ListableBeanFactory beanFactory;

  List<DomainEventHandler<?>> handlersFor(final Class<? extends DomainEvent> eventType) {
    final var metadata = new EventSubscriptionMetadata(beanFactory);
    return Arrays.stream(metadata.subscriberNames(eventType))
        .<DomainEventHandler<?>>map(name -> beanFactory.getBean(name, DomainEventHandler.class))
        .toList();
  }
}
