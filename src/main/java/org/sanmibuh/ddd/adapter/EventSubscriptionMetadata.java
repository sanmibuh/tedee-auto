package org.sanmibuh.ddd.adapter;

import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.core.GenericTypeResolver;

@RequiredArgsConstructor
final class EventSubscriptionMetadata {

  private final ListableBeanFactory beanFactory;

  boolean hasSubscribers(final Class<? extends DomainEvent> eventType) {
    for (final var beanName :
        beanFactory.getBeanNamesForType(DomainEventHandler.class, true, false)) {
      final var handlerType = beanFactory.getType(beanName, false);
      if (handlerType != null
          && eventType.equals(
              GenericTypeResolver.resolveTypeArgument(handlerType, DomainEventHandler.class))) {
        return true;
      }
    }
    return false;
  }
}
