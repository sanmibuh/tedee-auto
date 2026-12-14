package org.sanmibuh.tedee.bridge.domain.event;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.util.List;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.sanmibuh.ddd.domain.DomainEvent;
import org.sanmibuh.ddd.event.EventPayloadFixture;

@ExtendWith(SoftAssertionsExtension.class)
class BridgeEventSerializationTest {

  private final List<Class<? extends DomainEvent<?>>> eventTypes =
      new ClassFileImporter()
              .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
              .importPackages("org.sanmibuh.tedee.bridge.domain.event")
              .stream()
              .filter(eventType -> eventType.isAssignableTo(DomainEvent.class))
              .filter(eventType -> !eventType.isInterface())
              .filter(eventType -> !eventType.getModifiers().contains(JavaModifier.ABSTRACT))
              .map(BridgeEventSerializationTest::reflect)
              .toList();

  @InjectSoftAssertions private BDDSoftAssertions softly;

  @Test
  void should_deserializeHistoricalPayloadOfEveryBridgeEvent_whenEventExists() {
    for (final var eventType : eventTypes) {
      final var restored =
          EventPayloadFixture.deserialize(eventType, EventPayloadFixture.rawPayload(eventType));

      softly.then(restored).as("historical payload of %s", eventType.getName()).isNotNull();
    }
  }

  @Test
  void should_roundTripEveryBridgeEvent_whenSerializingRestoredPayload() {
    for (final var eventType : eventTypes) {
      final var restored =
          EventPayloadFixture.deserialize(eventType, EventPayloadFixture.rawPayload(eventType));

      softly
          .then(EventPayloadFixture.deserialize(eventType, EventPayloadFixture.serialize(restored)))
          .as("round-trip of %s", eventType.getName())
          .isEqualTo(restored);
    }
  }

  @SuppressWarnings("unchecked")
  private static Class<? extends DomainEvent<?>> reflect(final JavaClass eventType) {
    return (Class<? extends DomainEvent<?>>) eventType.reflect();
  }
}
