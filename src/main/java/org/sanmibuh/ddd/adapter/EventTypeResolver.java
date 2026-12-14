package org.sanmibuh.ddd.adapter;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import org.sanmibuh.ddd.domain.DomainEvent;

final class EventTypeResolver {

  private final Map<String, Class<? extends DomainEvent<?>>> typesById = new HashMap<>();

  EventTypeResolver(final Iterable<Class<? extends DomainEvent<?>>> eventTypes) {
    for (final var eventType : eventTypes) {
      final var id = identifierOf(eventType);
      final var previous = typesById.putIfAbsent(id, eventType);
      if (previous != null) {
        throw new IllegalStateException(
            "Duplicate domain event identifier %s for %s and %s"
                .formatted(id, previous.getName(), eventType.getName()));
      }
    }
  }

  Class<? extends DomainEvent<?>> resolve(final String eventType) {
    final var eventClass = typesById.get(eventType);
    if (eventClass == null) {
      throw new UnknownEventTypeException(eventType);
    }
    return eventClass;
  }

  static String identifierOf(final Class<? extends DomainEvent<?>> eventType) {
    return identifierOfClass(eventType);
  }

  static String identifierOf(final DomainEvent<?> event) {
    return identifierOfClass(event.getClass());
  }

  private static String identifierOfClass(final Class<?> eventType) {
    return markerOf(eventType).getSimpleName() + "." + eventType.getSimpleName();
  }

  private static Class<?> markerOf(final Class<?> eventType) {
    return Arrays.stream(eventType.getInterfaces())
        .filter(candidate -> candidate != DomainEvent.class)
        .filter(DomainEvent.class::isAssignableFrom)
        .findFirst()
        .orElseThrow(() ->
            new IllegalStateException(
                "Domain event %s must implement an aggregate event marker"
                    .formatted(eventType.getName())));
  }
}
