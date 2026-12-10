package org.sanmibuh.framework.bot.telegram;

import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicReference;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.domain.AggregateRootId;
import org.springframework.scheduling.TaskScheduler;

@RequiredArgsConstructor
public final class DeviceDisconnectionAlertManager {

  private final TaskScheduler taskScheduler;
  private final Clock clock;
  private final DisconnectionProperties properties;
  private final TelegramBotGateway gateway;
  private final Map<AggregateRootId<?>, OutageState> outages = new ConcurrentHashMap<>();

  public void onDisconnected(final AggregateRootId<?> deviceId, final String message) {
    outages.computeIfAbsent(deviceId, key -> scheduleAlert(key, message));
  }

  public void onConnected(final AggregateRootId<?> deviceId, final String message) {
    final var failure = new AtomicReference<RuntimeException>();
    outages.computeIfPresent(
        deviceId,
        (_, state) -> {
          switch (state) {
            case OutageState.Pending(_, final var future) -> future.cancel(false);
            case OutageState.Alerted() -> {
              try {
                gateway.sendMessage(message);
              } catch (final RuntimeException exception) {
                failure.set(exception);
              }
            }
          }
          return null;
        });
    final var exception = failure.get();
    if (exception != null) {
      throw exception;
    }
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
    final var failure = new AtomicReference<RuntimeException>();
    outages.computeIfPresent(
        deviceId,
        (_, state) -> {
          if (state instanceof OutageState.Pending(final var currentToken, _)
              && currentToken.equals(token)) {
            try {
              gateway.sendMessage(message);
              return new OutageState.Alerted();
            } catch (final RuntimeException exception) {
              failure.set(exception);
              return null;
            }
          }
          return state;
        });
    final var exception = failure.get();
    if (exception != null) {
      throw exception;
    }
  }

  private sealed interface OutageState {

    record Pending(Object token, ScheduledFuture<?> future) implements OutageState {}

    record Alerted() implements OutageState {}
  }
}
