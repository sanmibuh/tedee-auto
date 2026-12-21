package org.sanmibuh.ddd.adapter.outbox;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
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
    return markerOf(eventType).getSimpleName() + "." + eventType.getSimpleName();
  }

  static String identifierOf(final DomainEvent<?> event) {
    return identifierOfClass(event.getClass());
  }

  private static String identifierOfClass(final Class<?> eventType) {
    return markerOf(eventType).getSimpleName() + "." + eventType.getSimpleName();
  }

  private static Class<?> markerOf(final Class<?> eventType) {
    final var markers = markersOf(eventType);
    if (markers.size() != 1) {
      throw new IllegalStateException(
          "Domain event %s must implement exactly one aggregate event marker but implements %d: %s"
              .formatted(eventType.getName(), markers.size(), markers));
    }
    return markers.getFirst();
  }

  private static List<Class<?>> markersOf(final Class<?> eventType) {
    return Arrays.stream(eventType.getInterfaces())
        .filter(candidate -> candidate != DomainEvent.class)
        .filter(DomainEvent.class::isAssignableFrom)
        .toList();
  }
}
