package org.sanmibuh.ddd.event;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.assertj.core.api.BDDSoftAssertions;
import org.sanmibuh.ddd.domain.DomainEvent;

public final class EventSerializationVerifier {

  private final String eventPackage;
  private final Map<Class<? extends DomainEvent<?>>, Supplier<DomainEvent<?>>> expectedEvents =
      new LinkedHashMap<>();

  private EventSerializationVerifier(final String eventPackage) {
    this.eventPackage = eventPackage;
  }

  public static EventSerializationVerifier forPackage(final String eventPackage) {
    return new EventSerializationVerifier(eventPackage);
  }

  public EventSerializationVerifier expecting(
      final Class<? extends DomainEvent<?>> eventType,
      final Supplier<DomainEvent<?>> expectedEvent) {
    expectedEvents.put(eventType, expectedEvent);
    return this;
  }

  public void verify() {
    final var discovered = discoverEventTypes();
    BDDSoftAssertions.thenSoftly(softly -> {
      assertEveryEventHasExpectation(softly, discovered);
      assertHistoricalPayloads(softly, discovered);
      assertRoundTrips(softly, discovered);
    });
  }

  private void assertEveryEventHasExpectation(
      final BDDSoftAssertions softly, final List<Class<? extends DomainEvent<?>>> discovered) {
    for (final var eventType : discovered) {
      softly
          .then(expectedEvents)
          .as("expected event for %s in %s", eventType.getName(), eventPackage)
          .containsKey(eventType);
    }
  }

  private void assertHistoricalPayloads(
      final BDDSoftAssertions softly, final List<Class<? extends DomainEvent<?>>> discovered) {
    for (final var eventType : discovered) {
      final var expected = expectedEvents.get(eventType);
      if (expected == null) {
        continue;
      }
      final var restored =
          EventPayloadFixture.deserialize(eventType, EventPayloadFixture.rawPayload(eventType));

      softly
          .then(restored)
          .as("historical payload of %s", eventType.getName())
          .isEqualTo(expected.get());
    }
  }

  private void assertRoundTrips(
      final BDDSoftAssertions softly, final List<Class<? extends DomainEvent<?>>> discovered) {
    for (final var eventType : discovered) {
      final var expected = expectedEvents.get(eventType);
      if (expected == null) {
        continue;
      }
      final var restored =
          EventPayloadFixture.deserialize(eventType, EventPayloadFixture.serialize(expected.get()));

      softly.then(restored).as("round-trip of %s", eventType.getName()).isEqualTo(expected.get());
    }
  }

  private List<Class<? extends DomainEvent<?>>> discoverEventTypes() {
    return new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages(eventPackage)
            .stream()
            .filter(eventType -> eventType.isAssignableTo(DomainEvent.class))
            .filter(eventType -> !eventType.isInterface())
            .filter(eventType -> !eventType.getModifiers().contains(JavaModifier.ABSTRACT))
            .map(EventSerializationVerifier::reflect)
            .toList();
  }

  @SuppressWarnings("unchecked")
  private static Class<? extends DomainEvent<?>> reflect(final JavaClass eventType) {
    return (Class<? extends DomainEvent<?>>) eventType.reflect();
  }
}
