package org.sanmibuh.ddd.adapter;

import java.util.List;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.sanmibuh.ddd.domain.AggregateRoot;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.sanmibuh.ddd.domain.NoSubscribersRequired;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.sanmibuh.ddd.port.EventBus;

@Slf4j
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public final class InMemoryEventBus implements EventBus {

  private final EventSubscriberResolver resolver;

  @Override
  public void publish(final AggregateRoot<?, ?, ?> aggregate) {
    aggregate.domainEvents().forEach(this::publishEvent);
  }

  @SuppressWarnings("unchecked")
  private void publishEvent(final DomainEvent event) {
    log.info("Dispatching domain event {}", event);
    final var handlers = resolver.handlersFor(event.getClass());
    if (isDropped(event, handlers)) {
      log.warn(
          "No handler registered for domain event {}; the event was dropped and not delivered.",
          event.getClass().getName());
      return;
    }
    for (final var handler : handlers) {
      ((DomainEventHandler<DomainEvent>) handler).handle(event);
    }
  }

  private static boolean isDropped(
      final DomainEvent event, final List<DomainEventHandler<?>> handlers) {
    return handlers.isEmpty() && !event.getClass().isAnnotationPresent(NoSubscribersRequired.class);
  }
}
