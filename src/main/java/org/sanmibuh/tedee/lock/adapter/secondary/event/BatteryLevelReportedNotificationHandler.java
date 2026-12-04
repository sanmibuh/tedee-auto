package org.sanmibuh.tedee.lock.adapter.secondary.event;

import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.sanmibuh.framework.notifier.Notifier;
import org.sanmibuh.tedee.lock.domain.event.BatteryLevelReported;

@RequiredArgsConstructor
public final class BatteryLevelReportedNotificationHandler
    implements DomainEventHandler<BatteryLevelReported> {

  private final Notifier notifier;
  private final LocalizedMessages messages;

  @Override
  public void handle(final BatteryLevelReported event) {
    final var battery = event.battery();
    notifier.notify(
        messages.get(
            "battery.level." + battery.category().name().toLowerCase(Locale.ROOT),
            battery.level(),
            event.name()));
  }
}
