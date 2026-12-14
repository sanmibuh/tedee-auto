package org.sanmibuh.tedee.lock.adapter.secondary.event;

import static org.assertj.core.api.BDDAssertions.then;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;
import static org.sanmibuh.tedee.NotificationTestSupport.SPANISH;
import static org.sanmibuh.tedee.NotificationTestSupport.localizedMessages;

import java.util.Locale;
import java.util.stream.Stream;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.BDDMockito;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.ddd.DomainContextFixture;
import org.sanmibuh.framework.notifier.Notifier;
import org.sanmibuh.tedee.lock.domain.event.LockStatusReported;
import org.sanmibuh.tedee.lock.domain.vo.LockJamStatus;
import org.sanmibuh.tedee.lock.domain.vo.LockState;

@ExtendWith(MockitoExtension.class)
class LockStatusReportedNotificationHandlerTest {

  @Mock Notifier notifier;

  static Stream<Arguments> localizedNotifications() {
    return Stream.of(
        argumentSet(
            "English",
            Locale.ENGLISH,
            "🔐 Lock Front door is locked",
            "🚨 The lock Front door is jammed!"),
        argumentSet(
            "Spanish",
            SPANISH,
            "🔐 La cerradura Front door está bloqueada",
            "🚨 ¡La cerradura Front door está atascada!"));
  }

  static Stream<Locale> locales() {
    return Stream.of(Locale.ENGLISH, SPANISH);
  }

  @ParameterizedTest
  @MethodSource("localizedNotifications")
  void should_notifyLocalizedState_whenHandlingReportedClosedState(
      final Locale locale, final String stateMessage, final String jamMessage) {
    final var sut = new LockStatusReportedNotificationHandler(notifier, localizedMessages(locale));

    sut.handle(
        new LockStatusReported(
            DomainContextFixture.metadata(),
            42,
            "Front door",
            LockState.CLOSED,
            LockJamStatus.NOT_JAMMED));

    BDDMockito.then(notifier).should().notify(stateMessage);
  }

  @ParameterizedTest
  @MethodSource("localizedNotifications")
  void should_notifyLocalizedJamAlert_whenHandlingJammedStatus(
      final Locale locale, final String stateMessage, final String jamMessage) {
    final var sut = new LockStatusReportedNotificationHandler(notifier, localizedMessages(locale));

    sut.handle(
        new LockStatusReported(
            DomainContextFixture.metadata(),
            42,
            "Front door",
            LockState.CLOSED,
            LockJamStatus.JAMMED));

    BDDMockito.then(notifier).should().notify(jamMessage);
  }

  @ParameterizedTest
  @MethodSource("locales")
  void should_defineMessageForEveryState_whenLoadingLocalizedCatalog(final Locale locale) {
    final var messages = localizedMessages(locale);

    for (final var state : LockState.values()) {
      final var message = messages.get("lock.state." + state.name().toLowerCase(Locale.ROOT), "x");
      then(message).isNotBlank();
    }
  }
}
