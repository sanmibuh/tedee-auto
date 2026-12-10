package org.sanmibuh.framework.bot.telegram;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.ScheduledFuture;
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

@ExtendWith(MockitoExtension.class)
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
      given(taskScheduler.schedule(any(Runnable.class), any(Instant.class)))
          .willReturn((ScheduledFuture) scheduledFuture);

      sut.onDisconnected(DEVICE_ID, DISCONNECTED_MESSAGE);
      sut.onDisconnected(DEVICE_ID, DISCONNECTED_MESSAGE);

      verify(taskScheduler, times(1)).schedule(any(Runnable.class), any(Instant.class));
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
  }

  private record StubDeviceId(Integer value) implements AggregateRootId<Integer> {}
}
