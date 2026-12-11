package org.sanmibuh.tedee.bridge.adapter.secondary.event;

import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.sanmibuh.framework.bot.telegram.DeviceDisconnectionAlertManager;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.sanmibuh.tedee.bridge.domain.event.BridgeDisconnected;
import org.sanmibuh.tedee.bridge.domain.vo.BridgeId;

@RequiredArgsConstructor
public final class BridgeDisconnectedNotificationHandler
    implements DomainEventHandler<BridgeDisconnected> {

  private final DeviceDisconnectionAlertManager alertManager;
  private final LocalizedMessages messages;

  @Override
  public void handle(final BridgeDisconnected event) {
    alertManager.onDisconnected(BridgeId.SINGLETON, messages.get("bridge.disconnected"));
  }
}
