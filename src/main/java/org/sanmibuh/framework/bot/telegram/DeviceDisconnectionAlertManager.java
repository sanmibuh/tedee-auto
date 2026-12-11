package org.sanmibuh.framework.bot.telegram;

import java.time.Clock;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicReference;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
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
    outages.compute(deviceId, (key, state) -> state != null ? state : scheduleAlert(key, message));
  }

  public void onConnected(final AggregateRootId<?> deviceId, final String message) {
    updateOutage(
        deviceId,
        state -> {
          state.onConnected(gateway, message);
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
    updateOutage(
        deviceId,
        state ->
            state instanceof OutageState.Pending pending
                ? pending.onThresholdElapsed(token, gateway, message)
                : state);
  }

  private void updateOutage(final AggregateRootId<?> deviceId, final OutageTransition transition) {
    final var failure = new AtomicReference<RuntimeException>();
    outages.computeIfPresent(
        deviceId,
        (_, state) -> {
          try {
            return transition.apply(state);
          } catch (final RuntimeException exception) {
            failure.set(exception);
            return null;
          }
        });
    Optional.ofNullable(failure.get())
        .ifPresent(exception -> {
          throw exception;
        });
  }

  @FunctionalInterface
  private interface OutageTransition {

    @Nullable OutageState apply(OutageState state);
  }

  private sealed interface OutageState {

    void onConnected(TelegramBotGateway gateway, String message);

    record Pending(Object token, ScheduledFuture<?> future) implements OutageState {

      @Override
      public void onConnected(final TelegramBotGateway gateway, final String message) {
        future.cancel(false);
      }

      OutageState onThresholdElapsed(
          final Object elapsedToken, final TelegramBotGateway gateway, final String message) {
        if (!token.equals(elapsedToken)) {
          return this;
        }
        gateway.sendMessage(message);
        return new Alerted();
      }
    }

    record Alerted() implements OutageState {

      @Override
      public void onConnected(final TelegramBotGateway gateway, final String message) {
        gateway.sendMessage(message);
      }
    }
  }
}
