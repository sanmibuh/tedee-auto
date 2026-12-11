package org.sanmibuh.framework.bot.telegram;

import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.sanmibuh.ddd.domain.AggregateRootId;
import org.springframework.scheduling.TaskScheduler;

@RequiredArgsConstructor
public final class DeviceDisconnectionAlertManager {

  private final TaskScheduler taskScheduler;
  private final Clock clock;
  private final DisconnectionProperties properties;
  private final TelegramMessageDispatcher dispatcher;
  private final Map<AggregateRootId<?>, OutageState> outages = new ConcurrentHashMap<>();

  public void onDisconnected(final AggregateRootId<?> deviceId, final String message) {
    outages.computeIfAbsent(deviceId, key -> scheduleAlert(key, message));
  }

  public void onConnected(final AggregateRootId<?> deviceId, final String message) {
    outages.computeIfPresent(
        deviceId,
        (_, state) -> {
          state.onConnected(dispatcher, message);
          return null;
        });
  }

  private OutageState.Pending scheduleAlert(
      final AggregateRootId<?> deviceId, final String message) {
    final var token = new Object();
    final var future =
        taskScheduler.schedule(
            () -> sendAlert(deviceId, token, message),
            clock.instant().plus(properties.threshold()));
    return new OutageState.Pending(token, future);
  }

  private void sendAlert(
      final AggregateRootId<?> deviceId, final Object token, final String message) {
    outages.computeIfPresent(
        deviceId,
        (_, state) ->
            state instanceof OutageState.Pending(final var pendingToken, _)
                    && pendingToken.equals(token)
                ? escalate(deviceId, token, message)
                : state);
  }

  private @Nullable OutageState escalate(
      final AggregateRootId<?> deviceId, final Object token, final String message) {
    final var alerted = new OutageState.Alerted(token, new AtomicBoolean());
    return dispatcher.sendMessage(
            message, () -> alerted.delivered().set(true), () -> outages.remove(deviceId, alerted))
        ? alerted
        : null;
  }

  private sealed interface OutageState {

    void onConnected(TelegramMessageDispatcher dispatcher, String message);

    record Pending(Object token, ScheduledFuture<?> future) implements OutageState {

      @Override
      public void onConnected(final TelegramMessageDispatcher dispatcher, final String message) {
        future.cancel(false);
      }
    }

    record Alerted(Object token, AtomicBoolean delivered) implements OutageState {

      @Override
      public void onConnected(final TelegramMessageDispatcher dispatcher, final String message) {
        dispatcher.sendMessageIf(message, delivered::get);
      }
    }
  }
}
