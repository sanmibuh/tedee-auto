package org.sanmibuh.tedee.lock.adapter.primary.scheduler;

import static org.assertj.core.api.BDDAssertions.then;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.sanmibuh.tedee.NotificationTestSupport.SPANISH;
import static org.sanmibuh.tedee.NotificationTestSupport.localizedMessages;

import java.time.Clock;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.ddd.port.QueryBus;
import org.sanmibuh.framework.notifier.Notifier;
import org.sanmibuh.framework.notifier.telegram.SummaryProperties;
import org.sanmibuh.tedee.bridge.application.GetBridgeStatusQuery;
import org.sanmibuh.tedee.bridge.projection.status.ImmutableBridgeStatusProjection;
import org.sanmibuh.tedee.lock.application.GetAllLockStatusesQuery;
import org.sanmibuh.tedee.lock.projection.status.ImmutableLockStatusProjection;
import org.sanmibuh.tedee.lock.projection.status.LockStatusProjection.BatteryStatus;
import org.sanmibuh.tedee.scheduling.TimezoneProperties;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.Trigger;
import org.springframework.scheduling.support.SimpleTriggerContext;

@ExtendWith(MockitoExtension.class)
class DailyStatusSummarySchedulerTest {

  private static final String CRON = "0 0 9 * * *";
  private static final String TIMEZONE = "Europe/Madrid";

  @Mock TaskScheduler taskScheduler;
  @Mock QueryBus queryBus;
  @Mock Notifier notifier;

  @Captor ArgumentCaptor<Runnable> taskCaptor;
  @Captor ArgumentCaptor<Trigger> triggerCaptor;

  @Nested
  class SchedulingSummary {

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void should_skipScheduling_whenCronIsBlank(final String cron) {
      final var sut =
          new DailyStatusSummaryScheduler(
              taskScheduler,
              new SummaryProperties(cron),
              new TimezoneProperties(TIMEZONE),
              queryBus,
              notifier,
              localizedMessages(Locale.ENGLISH));

      sut.afterSingletonsInstantiated();

      verifyNoInteractions(taskScheduler);
    }

    @Test
    void should_scheduleSummaryTaskInConfiguredTimezone_whenCronIsConfigured() {
      final var madrid = ZoneId.of(TIMEZONE);
      final var schedulerClock =
          Clock.fixed(
              ZonedDateTime.of(2026, 1, 15, 0, 0, 0, 0, madrid).toInstant(), ZoneId.of("UTC"));
      final var sut =
          new DailyStatusSummaryScheduler(
              taskScheduler,
              new SummaryProperties(CRON),
              new TimezoneProperties(TIMEZONE),
              queryBus,
              notifier,
              localizedMessages(Locale.ENGLISH));

      sut.afterSingletonsInstantiated();

      verify(taskScheduler).schedule(taskCaptor.capture(), triggerCaptor.capture());
      then(triggerCaptor.getValue().nextExecution(new SimpleTriggerContext(schedulerClock)))
          .isEqualTo(ZonedDateTime.of(2026, 1, 15, 9, 0, 0, 0, madrid).toInstant());
    }
  }

  @Nested
  class SendingSummary {

    static Stream<Arguments> localizedHealthySummaries() {
      return Stream.of(
          argumentSet(
              "English",
              Locale.ENGLISH,
              """
              📋 Daily status summary:
              Bridge is connected
              🔐 Lock Front door is locked
              Lock Front door is connected
              Battery high: 85% (lock Front door)
              🚪 Lock Back door is open
              Lock Back door is disconnected
              Battery low: 30% (lock Back door)\
              """),
          argumentSet(
              "Spanish",
              SPANISH,
              """
              📋 Resumen diario de estado:
              El Bridge está conectado
              🔐 La cerradura Front door está bloqueada
              La cerradura Front door está conectada
              Batería alta: 85% (cerradura Front door)
              🚪 La cerradura Back door está abierta
              La cerradura Back door está desconectada
              Batería baja: 30% (cerradura Back door)\
              """));
    }

    @ParameterizedTest
    @MethodSource("localizedHealthySummaries")
    void should_notifyLocalizedCombinedSummary_whenBridgeAndLocksAreAvailable(
        final Locale locale, final String expectedMessage) {
      given(queryBus.dispatch(new GetBridgeStatusQuery()))
          .willReturn(ImmutableBridgeStatusProjection.builder().connected(true).build());
      given(queryBus.dispatch(new GetAllLockStatusesQuery()))
          .willReturn(
              List.of(
                  ImmutableLockStatusProjection.builder()
                      .id(42)
                      .name("Front door")
                      .state("closed")
                      .connected(true)
                      .battery(new BatteryStatus(85, "high"))
                      .build(),
                  ImmutableLockStatusProjection.builder()
                      .id(7)
                      .name("Back door")
                      .state("open")
                      .connected(false)
                      .battery(new BatteryStatus(30, "low"))
                      .build()));
      final var sut =
          new DailyStatusSummaryScheduler(
              taskScheduler,
              new SummaryProperties(CRON),
              new TimezoneProperties(TIMEZONE),
              queryBus,
              notifier,
              localizedMessages(locale));
      sut.afterSingletonsInstantiated();
      verify(taskScheduler).schedule(taskCaptor.capture(), triggerCaptor.capture());

      taskCaptor.getValue().run();

      verify(notifier).notify(expectedMessage);
    }

    static Stream<Arguments> localizedUnavailableFieldSummaries() {
      return Stream.of(
          argumentSet(
              "English",
              Locale.ENGLISH,
              """
              📋 Daily status summary:
              Bridge is disconnected
              ❓ Lock Front door has unknown state
              Lock Front door connection status is unavailable
              Battery level is unavailable (lock Front door)\
              """),
          argumentSet(
              "Spanish",
              SPANISH,
              """
              📋 Resumen diario de estado:
              El Bridge está desconectado
              ❓ La cerradura Front door tiene un estado desconocido
              El estado de conexión de la cerradura Front door no está disponible
              Nivel de batería no disponible (cerradura Front door)\
              """));
    }

    @ParameterizedTest
    @MethodSource("localizedUnavailableFieldSummaries")
    void should_renderUnavailableLockAndBridgeFields_whenOptionalAttributesAreAbsent(
        final Locale locale, final String expectedMessage) {
      given(queryBus.dispatch(new GetBridgeStatusQuery()))
          .willReturn(ImmutableBridgeStatusProjection.builder().connected(false).build());
      given(queryBus.dispatch(new GetAllLockStatusesQuery()))
          .willReturn(
              List.of(
                  ImmutableLockStatusProjection.builder()
                      .id(42)
                      .name("Front door")
                      .state("unknown")
                      .build()));
      final var sut =
          new DailyStatusSummaryScheduler(
              taskScheduler,
              new SummaryProperties(CRON),
              new TimezoneProperties(TIMEZONE),
              queryBus,
              notifier,
              localizedMessages(locale));
      sut.afterSingletonsInstantiated();
      verify(taskScheduler).schedule(taskCaptor.capture(), triggerCaptor.capture());

      taskCaptor.getValue().run();

      verify(notifier).notify(expectedMessage);
    }

    static Stream<Arguments> localizedEmptyLocksSummaries() {
      return Stream.of(
          argumentSet(
              "English",
              Locale.ENGLISH,
              """
              📋 Daily status summary:
              Bridge status is unavailable
              No paired locks found.\
              """),
          argumentSet(
              "Spanish",
              SPANISH,
              """
              📋 Resumen diario de estado:
              El estado del Bridge no está disponible
              No se han encontrado cerraduras vinculadas.\
              """));
    }

    @ParameterizedTest
    @MethodSource("localizedEmptyLocksSummaries")
    void
        should_renderEmptyLocksAndUnavailableBridge_whenNoLocksArePairedAndBridgeConnectionIsUnknown(
            final Locale locale, final String expectedMessage) {
      given(queryBus.dispatch(new GetBridgeStatusQuery()))
          .willReturn(ImmutableBridgeStatusProjection.builder().build());
      given(queryBus.dispatch(new GetAllLockStatusesQuery())).willReturn(List.of());
      final var sut =
          new DailyStatusSummaryScheduler(
              taskScheduler,
              new SummaryProperties(CRON),
              new TimezoneProperties(TIMEZONE),
              queryBus,
              notifier,
              localizedMessages(locale));
      sut.afterSingletonsInstantiated();
      verify(taskScheduler).schedule(taskCaptor.capture(), triggerCaptor.capture());

      taskCaptor.getValue().run();

      verify(notifier).notify(expectedMessage);
    }

    static Stream<Arguments> localizedQueryFailureSummaries() {
      return Stream.of(
          argumentSet(
              "English",
              Locale.ENGLISH,
              """
              📋 Daily status summary:
              Bridge status is unavailable
              Lock status is unavailable\
              """),
          argumentSet(
              "Spanish",
              SPANISH,
              """
              📋 Resumen diario de estado:
              El estado del Bridge no está disponible
              El estado de las cerraduras no está disponible\
              """));
    }

    @ParameterizedTest
    @MethodSource("localizedQueryFailureSummaries")
    void should_renderUnavailableSections_whenBridgeAndLockQueriesFail(
        final Locale locale, final String expectedMessage) {
      given(queryBus.dispatch(new GetBridgeStatusQuery()))
          .willThrow(new StubIntegrationException("Bridge down"));
      given(queryBus.dispatch(new GetAllLockStatusesQuery()))
          .willThrow(new StubIntegrationException("Locks down"));
      final var sut =
          new DailyStatusSummaryScheduler(
              taskScheduler,
              new SummaryProperties(CRON),
              new TimezoneProperties(TIMEZONE),
              queryBus,
              notifier,
              localizedMessages(locale));
      sut.afterSingletonsInstantiated();
      verify(taskScheduler).schedule(taskCaptor.capture(), triggerCaptor.capture());

      taskCaptor.getValue().run();

      verify(notifier).notify(expectedMessage);
    }
  }

  private static final class StubIntegrationException
      extends org.sanmibuh.ddd.domain.IntegrationException {

    private StubIntegrationException(final String message) {
      super(message);
    }
  }
}
