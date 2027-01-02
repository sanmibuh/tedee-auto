package org.sanmibuh.ddd.adapter;

import java.util.Arrays;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.core.annotation.AnnotationAwareOrderComparator;

@RequiredArgsConstructor
public final class EventSubscriberResolver {

  private final ListableBeanFactory beanFactory;

  public List<DomainEventHandler<DomainEvent<?>>> handlersFor(final DomainEvent<?> event) {
    final var metadata = new EventSubscriptionMetadata(beanFactory);
    return Arrays.stream(metadata.subscriberNames(event))
        .map(this::resolve)
        .sorted(AnnotationAwareOrderComparator.INSTANCE)
        .toList();
  }

  @SuppressWarnings("unchecked")
  private DomainEventHandler<DomainEvent<?>> resolve(final String beanName) {
    return beanFactory.getBean(beanName, DomainEventHandler.class);
  }
}
