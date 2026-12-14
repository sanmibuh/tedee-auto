package org.sanmibuh.ddd.event;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import lombok.SneakyThrows;
import org.sanmibuh.ddd.domain.DomainEvent;
import tools.jackson.databind.json.JsonMapper;

public final class EventSerializationSupport {

  private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

  private EventSerializationSupport() {}

  public static List<Class<? extends DomainEvent<?>>> concreteEventsIn(final String eventPackage) {
    return new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages(eventPackage)
            .stream()
            .filter(eventType -> eventType.isAssignableTo(DomainEvent.class))
            .filter(eventType -> !eventType.isInterface())
            .filter(eventType -> !eventType.getModifiers().contains(JavaModifier.ABSTRACT))
            .map(EventSerializationSupport::reflect)
            .toList();
  }

  @SuppressWarnings("unchecked")
  public static Class<? extends DomainEvent<?>> typeOf(final DomainEvent<?> event) {
    return (Class<? extends DomainEvent<?>>) event.getClass();
  }

  public static String historicalPayload(final Class<?> eventType) {
    return read(eventType);
  }

  public static <E> E deserialize(final Class<E> eventType, final String payload) {
    return JSON_MAPPER.readValue(payload, eventType);
  }

  public static String serialize(final Object event) {
    return JSON_MAPPER.writeValueAsString(event);
  }

  @SneakyThrows
  private static String read(final Class<?> eventType) {
    final var resource = "/" + eventType.getName().replace('.', '/') + ".json";
    final var stream = open(resource, eventType);
    try (stream) {
      return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  private static InputStream open(final String resource, final Class<?> eventType) {
    final var stream = EventSerializationSupport.class.getResourceAsStream(resource);
    if (stream == null) {
      throw new IllegalStateException(
          "Missing event payload fixture for %s: expected %s"
              .formatted(eventType.getName(), resource));
    }
    return stream;
  }

  @SuppressWarnings("unchecked")
  private static Class<? extends DomainEvent<?>> reflect(final JavaClass eventType) {
    return (Class<? extends DomainEvent<?>>) eventType.reflect();
  }
}
