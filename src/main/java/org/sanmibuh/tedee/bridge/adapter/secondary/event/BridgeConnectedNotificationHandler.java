package org.sanmibuh.tedee.bridge.adapter.secondary.event;

import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.sanmibuh.framework.bot.telegram.DeviceDisconnectionAlertManager;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.sanmibuh.tedee.bridge.domain.event.BridgeConnected;
import org.sanmibuh.tedee.bridge.domain.vo.BridgeId;

@RequiredArgsConstructor
public final class BridgeConnectedNotificationHandler
    implements DomainEventHandler<BridgeConnected> {

  private final DeviceDisconnectionAlertManager alertManager;
  private final LocalizedMessages messages;

  @Override
  public void handle(final BridgeConnected event) {
    alertManager.onConnected(BridgeId.SINGLETON, messages.get("bridge.connected"));
  }
}
