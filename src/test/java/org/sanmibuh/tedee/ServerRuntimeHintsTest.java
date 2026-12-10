package org.sanmibuh.tedee;

import static org.assertj.core.api.BDDAssertions.then;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.sanmibuh.tedee.notification.DisconnectionProperties;
import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.predicate.RuntimeHintsPredicates;

class ServerRuntimeHintsTest {

  private final ServerRuntimeHints sut = new ServerRuntimeHints();

  @ParameterizedTest
  @ValueSource(classes = {ServerProperties.class, DisconnectionProperties.class})
  void should_registerPropertiesForValidation_whenCalled(final Class<?> type) {
    final var hints = new RuntimeHints();

    sut.registerHints(hints, getClass().getClassLoader());

    then(RuntimeHintsPredicates.reflection()
            .onType(type)
            .withMemberCategories(
                MemberCategory.ACCESS_DECLARED_FIELDS, MemberCategory.INVOKE_DECLARED_METHODS)
            .test(hints))
        .isTrue();
  }
}
