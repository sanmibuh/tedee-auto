package org.sanmibuh.tedee.automation;

import static org.assertj.core.api.BDDAssertions.then;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.sanmibuh.ddd.domain.DomainEvent;

class EventTypeIdentityTest {

  private static final ClassFileImporter IMPORTER =
      new ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS);

  @Test
  void should_preserveLockEventIdentifiers_whenEventsAreDeclared() {
    then(eventIdentifiersIn("org.sanmibuh.tedee.lock.domain.event"))
        .containsExactlyInAnyOrder(
            "LockEvent.BatteryLevelReported",
            "LockEvent.LockConnected",
            "LockEvent.LockCronExpressionAdded",
            "LockEvent.LockCronExpressionRemoved",
            "LockEvent.LockDisconnected",
            "LockEvent.LockRequested",
            "LockEvent.LockSettingsChanged",
            "LockEvent.LockStatusReported");
  }

  @Test
  void should_preserveBridgeEventIdentifiers_whenEventsAreDeclared() {
    then(eventIdentifiersIn("org.sanmibuh.tedee.bridge.domain.event"))
        .containsExactlyInAnyOrder(
            "BridgeEvent.BridgeCallbackAdded",
            "BridgeEvent.BridgeConnected",
            "BridgeEvent.BridgeDisconnected");
  }

  private static Iterable<String> eventIdentifiersIn(final String eventPackage) {
    return IMPORTER.importPackages(eventPackage).stream()
        .filter(eventType -> eventType.isAssignableTo(DomainEvent.class))
        .filter(eventType -> !eventType.isInterface())
        .filter(eventType -> !eventType.getModifiers().contains(JavaModifier.ABSTRACT))
        .map(EventTypeIdentityTest::identifierOf)
        .toList();
  }

  private static String identifierOf(final JavaClass eventType) {
    final var eventClass = eventType.reflect();
    final var marker =
        Arrays.stream(eventClass.getInterfaces())
            .filter(candidate -> candidate != DomainEvent.class)
            .filter(DomainEvent.class::isAssignableFrom)
            .findFirst()
            .orElseThrow();
    return marker.getSimpleName() + "." + eventClass.getSimpleName();
  }
}
