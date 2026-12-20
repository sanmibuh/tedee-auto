package org.sanmibuh.tedee.lock.adapter.secondary.event;

import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.sanmibuh.framework.bot.telegram.DeviceDisconnectionAlertManager;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.sanmibuh.tedee.lock.domain.event.LockDisconnected;
import org.sanmibuh.tedee.lock.domain.vo.LockId;

@RequiredArgsConstructor
public final class LockDisconnectedNotificationHandler
    implements DomainEventHandler<LockDisconnected> {

  private final DeviceDisconnectionAlertManager alertManager;
  private final LocalizedMessages messages;

  @Override
  public void handle(final LockDisconnected event) {
    alertManager.onDisconnected(
        new LockId(event.aggregateId()), messages.get("lock.disconnected", event.name()));
  }
}
