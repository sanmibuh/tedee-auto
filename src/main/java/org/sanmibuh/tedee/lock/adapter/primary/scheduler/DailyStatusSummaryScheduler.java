package org.sanmibuh.tedee.lock.adapter.primary.scheduler;

import java.time.ZoneId;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.domain.IntegrationException;
import org.sanmibuh.ddd.port.QueryBus;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.sanmibuh.framework.notifier.Notifier;
import org.sanmibuh.framework.notifier.telegram.SummaryProperties;
import org.sanmibuh.tedee.bridge.application.GetBridgeStatusQuery;
import org.sanmibuh.tedee.lock.application.GetAllLockStatusesQuery;
import org.sanmibuh.tedee.lock.projection.status.LockStatusProjection;
import org.sanmibuh.tedee.scheduling.TimezoneProperties;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.support.CronTrigger;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public final class DailyStatusSummaryScheduler implements SmartInitializingSingleton {

  private final TaskScheduler taskScheduler;
  private final SummaryProperties summaryProperties;
  private final TimezoneProperties timezoneProperties;
  private final QueryBus queryBus;
  private final Notifier notifier;
  private final LocalizedMessages messages;

  @Override
  @SuppressWarnings("FutureReturnValueIgnored")
  public void afterSingletonsInstantiated() {
    if (summaryProperties.cron().isBlank()) {
      return;
    }
    taskScheduler.schedule(
        this::sendSummary,
        new CronTrigger(summaryProperties.cron(), ZoneId.of(timezoneProperties.timezone())));
  }

  private void sendSummary() {
    final var bridgeLine = renderBridgeLine();
    final var lockLines = renderLocksSection();
    final var summary =
        Stream.concat(Stream.of(messages.get("summary.header"), bridgeLine), lockLines)
            .reduce((first, second) -> first + "\n" + second)
            .orElseThrow();
    notifier.notify(summary);
  }

  private String renderBridgeLine() {
    try {
      return queryBus
          .dispatch(new GetBridgeStatusQuery())
          .connected()
          .map(connected -> messages.get(connected ? "bridge.connected" : "bridge.disconnected"))
          .orElseGet(() -> messages.get("summary.bridge.unavailable"));
    } catch (final IntegrationException _) {
      return messages.get("summary.bridge.unavailable");
    }
  }

  private Stream<String> renderLocksSection() {
    try {
      final var locks = queryBus.dispatch(new GetAllLockStatusesQuery());
      return locks.isEmpty()
          ? Stream.of(messages.get("schedule.locks.empty"))
          : locks.stream().flatMap(this::renderLockLines);
    } catch (final IntegrationException _) {
      return Stream.of(messages.get("summary.locks.unavailable"));
    }
  }

  private Stream<String> renderLockLines(final LockStatusProjection lock) {
    final var stateLine = messages.get("lock.state." + lock.state(), lock.name());
    final var connectionLine =
        lock.connected()
            .map(connected ->
                messages.get(connected ? "lock.connected" : "lock.disconnected", lock.name()))
            .orElseGet(() -> messages.get("summary.lock.connection.unavailable", lock.name()));
    final var batteryLine =
        lock.battery()
            .map(battery ->
                messages.get("battery.level." + battery.category(), battery.level(), lock.name()))
            .orElseGet(() -> messages.get("summary.lock.battery.unavailable", lock.name()));
    return Stream.of(stateLine, connectionLine, batteryLine);
  }
}
