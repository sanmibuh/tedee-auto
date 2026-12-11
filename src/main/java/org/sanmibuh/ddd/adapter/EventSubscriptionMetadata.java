package org.sanmibuh.ddd.adapter;

import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.springframework.beans.factory.BeanFactoryUtils;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.core.ResolvableType;

@RequiredArgsConstructor
final class EventSubscriptionMetadata {

  private final ListableBeanFactory beanFactory;

  boolean hasSubscribers(final Class<? extends DomainEvent> eventType) {
    return subscriberNames(eventType).length > 0;
  }

  String[] subscriberNames(final Class<? extends DomainEvent> eventType) {
    final var handlerType =
        ResolvableType.forClassWithGenerics(DomainEventHandler.class, eventType);
    return BeanFactoryUtils.beanNamesForTypeIncludingAncestors(
        beanFactory, handlerType, true, false);
  }
}
