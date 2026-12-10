package org.sanmibuh.framework.bot.telegram;

import static org.assertj.core.api.BDDAssertions.thenThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import lombok.SneakyThrows;
import org.assertj.core.api.BDDSoftAssertions;
import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sanmibuh.ddd.domain.AggregateRootId;
import org.springframework.scheduling.TaskScheduler;

@ExtendWith({MockitoExtension.class, SoftAssertionsExtension.class})
class DeviceDisconnectionAlertManagerTest {

  private static final StubDeviceId DEVICE_ID = new StubDeviceId(42);
  private static final String DISCONNECTED_MESSAGE = "Lock Front door is disconnected";
  private static final String CONNECTED_MESSAGE = "Lock Front door is connected";
  private static final Instant NOW = Instant.parse("2026-01-15T10:00:00Z");
  private static final Duration THRESHOLD = Duration.ofMinutes(5);

  @Mock private TaskScheduler taskScheduler;
  @Mock private TelegramBotGateway gateway;
  @Mock private ScheduledFuture<?> scheduledFuture;

  @Captor private ArgumentCaptor<Runnable> taskCaptor;

  @InjectSoftAssertions private BDDSoftAssertions softly;

  private DeviceDisconnectionAlertManager sut;

  @BeforeEach
  void setUp() {
    sut =
        new DeviceDisconnectionAlertManager(
            taskScheduler,
            Clock.fixed(NOW, ZoneOffset.UTC),
            new DisconnectionProperties(THRESHOLD),
            gateway);
  }

  @Nested
  class DisconnectingDevice {

    @Test
    void should_scheduleAdminAlertAtThreshold_whenDeviceDisconnects() {
      sut.onDisconnected(DEVICE_ID, DISCONNECTED_MESSAGE);

      verify(taskScheduler).schedule(taskCaptor.capture(), eq(NOW.plus(THRESHOLD)));
      verifyNoInteractions(gateway);

      taskCaptor.getValue().run();

      verify(gateway).sendMessage(DISCONNECTED_MESSAGE);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void should_notScheduleDuplicateAlert_whenSameDeviceDisconnectsAgainDuringOutage() {
      given(taskScheduler.schedule(taskCaptor.capture(), any(Instant.class)))
          .willReturn((ScheduledFuture) scheduledFuture);

      sut.onDisconnected(DEVICE_ID, DISCONNECTED_MESSAGE);
      sut.onDisconnected(DEVICE_ID, DISCONNECTED_MESSAGE);
      taskCaptor.getValue().run();
      taskCaptor.getValue().run();

      verify(taskScheduler, times(1)).schedule(any(Runnable.class), any(Instant.class));
      verify(gateway, times(1)).sendMessage(DISCONNECTED_MESSAGE);
    }
  }

  @Nested
  class ConnectingDevice {

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void should_cancelPendingAlertWithoutNotifying_whenDeviceReconnectsBeforeThreshold() {
      given(taskScheduler.schedule(any(Runnable.class), any(Instant.class)))
          .willReturn((ScheduledFuture) scheduledFuture);
      sut.onDisconnected(DEVICE_ID, DISCONNECTED_MESSAGE);

      sut.onConnected(DEVICE_ID, CONNECTED_MESSAGE);

      verify(scheduledFuture).cancel(false);
      verifyNoInteractions(gateway);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void should_notifyAdminAndResetState_whenDeviceReconnectsAfterThresholdAlert() {
      given(taskScheduler.schedule(taskCaptor.capture(), any(Instant.class)))
          .willReturn((ScheduledFuture) scheduledFuture);
      sut.onDisconnected(DEVICE_ID, DISCONNECTED_MESSAGE);
      taskCaptor.getValue().run();

      sut.onConnected(DEVICE_ID, CONNECTED_MESSAGE);
      sut.onDisconnected(DEVICE_ID, DISCONNECTED_MESSAGE);

      verify(gateway).sendMessage(DISCONNECTED_MESSAGE);
      verify(gateway).sendMessage(CONNECTED_MESSAGE);
      verify(taskScheduler, times(2)).schedule(any(Runnable.class), any(Instant.class));
    }

    @Test
    void should_doNothing_whenDeviceConnectsWithoutPriorOutage() {
      sut.onConnected(DEVICE_ID, CONNECTED_MESSAGE);

      verifyNoInteractions(taskScheduler, gateway);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void should_notSendAlert_whenThresholdTaskRunsAfterReconnection() {
      given(taskScheduler.schedule(taskCaptor.capture(), any(Instant.class)))
          .willReturn((ScheduledFuture) scheduledFuture);
      sut.onDisconnected(DEVICE_ID, DISCONNECTED_MESSAGE);
      sut.onConnected(DEVICE_ID, CONNECTED_MESSAGE);

      taskCaptor.getValue().run();

      verifyNoInteractions(gateway);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void should_ignoreStaleThresholdTask_whenDeviceReconnectedAndDisconnectedAgain() {
      given(taskScheduler.schedule(taskCaptor.capture(), any(Instant.class)))
          .willReturn((ScheduledFuture) scheduledFuture);
      sut.onDisconnected(DEVICE_ID, DISCONNECTED_MESSAGE);
      sut.onConnected(DEVICE_ID, CONNECTED_MESSAGE);
      sut.onDisconnected(DEVICE_ID, DISCONNECTED_MESSAGE);

      final var tasks = taskCaptor.getAllValues();
      tasks.get(0).run();
      verifyNoInteractions(gateway);

      tasks.get(1).run();
      verify(gateway, times(1)).sendMessage(DISCONNECTED_MESSAGE);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void should_notSendRecovery_whenAlertDeliveryFailsAndDeviceLaterReconnects() {
      given(taskScheduler.schedule(taskCaptor.capture(), any(Instant.class)))
          .willReturn((ScheduledFuture) scheduledFuture);
      willThrow(new RuntimeException("Telegram down"))
          .given(gateway)
          .sendMessage(DISCONNECTED_MESSAGE);
      sut.onDisconnected(DEVICE_ID, DISCONNECTED_MESSAGE);

      thenThrownBy(() -> taskCaptor.getValue().run()).isInstanceOf(RuntimeException.class);
      sut.onConnected(DEVICE_ID, CONNECTED_MESSAGE);
      sut.onDisconnected(DEVICE_ID, DISCONNECTED_MESSAGE);

      verify(gateway, times(1)).sendMessage(DISCONNECTED_MESSAGE);
      verifyNoMoreInteractions(gateway);
      verify(taskScheduler, times(2)).schedule(any(Runnable.class), any(Instant.class));
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void should_resetState_whenRecoveryDeliveryFailsAndDeviceDisconnectsAgain() {
      given(taskScheduler.schedule(taskCaptor.capture(), any(Instant.class)))
          .willReturn((ScheduledFuture) scheduledFuture);
      sut.onDisconnected(DEVICE_ID, DISCONNECTED_MESSAGE);
      taskCaptor.getValue().run();
      willThrow(new RuntimeException("Telegram down"))
          .given(gateway)
          .sendMessage(CONNECTED_MESSAGE);

      thenThrownBy(() -> sut.onConnected(DEVICE_ID, CONNECTED_MESSAGE))
          .isInstanceOf(RuntimeException.class);
      sut.onDisconnected(DEVICE_ID, DISCONNECTED_MESSAGE);

      verify(taskScheduler, times(2)).schedule(any(Runnable.class), any(Instant.class));
    }

    @Test
    @SneakyThrows
    @SuppressWarnings({"unchecked", "rawtypes"})
    void should_deliverRecoveryAfterEscalation_whenDeviceReconnectsWhileEscalationIsInFlight() {
      given(taskScheduler.schedule(taskCaptor.capture(), any(Instant.class)))
          .willReturn((ScheduledFuture) scheduledFuture);
      final var sendingStarted = new CountDownLatch(1);
      final var allowSendToFinish = new CountDownLatch(1);
      willAnswer(
              _ -> {
                sendingStarted.countDown();
                allowSendToFinish.await(5, TimeUnit.SECONDS);
                return null;
              })
          .given(gateway)
          .sendMessage(DISCONNECTED_MESSAGE);
      sut.onDisconnected(DEVICE_ID, DISCONNECTED_MESSAGE);

      try (final var executor = Executors.newFixedThreadPool(2)) {
        final var alertFuture = executor.submit(() -> taskCaptor.getValue().run());
        softly.then(sendingStarted.await(5, TimeUnit.SECONDS)).isTrue();
        final var reconnectFuture =
            executor.submit(() -> sut.onConnected(DEVICE_ID, CONNECTED_MESSAGE));
        allowSendToFinish.countDown();
        alertFuture.get(5, TimeUnit.SECONDS);
        reconnectFuture.get(5, TimeUnit.SECONDS);
      }

      final var order = inOrder(gateway);
      order.verify(gateway).sendMessage(DISCONNECTED_MESSAGE);
      order.verify(gateway).sendMessage(CONNECTED_MESSAGE);
    }

    @Test
    @SneakyThrows
    @SuppressWarnings({"unchecked", "rawtypes"})
    void
        should_scheduleNewAlertAfterRecoveryFinishes_whenDeviceDisconnectsWhileRecoveryIsInFlight() {
      given(taskScheduler.schedule(taskCaptor.capture(), any(Instant.class)))
          .willReturn((ScheduledFuture) scheduledFuture);
      sut.onDisconnected(DEVICE_ID, DISCONNECTED_MESSAGE);
      taskCaptor.getValue().run();
      final var recoveryStarted = new CountDownLatch(1);
      final var disconnectEntered = new CountDownLatch(1);
      final var allowRecoveryToFinish = new CountDownLatch(1);
      final var lookupDeviceId =
          new AggregateRootId<Integer>() {
            @Override
            public Integer value() {
              return DEVICE_ID.value();
            }

            @Override
            public int hashCode() {
              disconnectEntered.countDown();
              return DEVICE_ID.hashCode();
            }

            @Override
            public boolean equals(final Object obj) {
              return DEVICE_ID.equals(obj);
            }
          };
      willAnswer(
              _ -> {
                recoveryStarted.countDown();
                allowRecoveryToFinish.await(5, TimeUnit.SECONDS);
                return null;
              })
          .given(gateway)
          .sendMessage(CONNECTED_MESSAGE);

      try (final var executor = Executors.newFixedThreadPool(2)) {
        final var reconnectFuture =
            executor.submit(() -> sut.onConnected(DEVICE_ID, CONNECTED_MESSAGE));
        softly.then(recoveryStarted.await(5, TimeUnit.SECONDS)).isTrue();
        final var disconnectFuture =
            executor.submit(() -> sut.onDisconnected(lookupDeviceId, DISCONNECTED_MESSAGE));
        softly.then(disconnectEntered.await(5, TimeUnit.SECONDS)).isTrue();
        allowRecoveryToFinish.countDown();
        reconnectFuture.get(5, TimeUnit.SECONDS);
        disconnectFuture.get(5, TimeUnit.SECONDS);
      }

      verify(taskScheduler, times(2)).schedule(any(Runnable.class), any(Instant.class));
    }
  }

  private record StubDeviceId(Integer value) implements AggregateRootId<Integer> {}
}
