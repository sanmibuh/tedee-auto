package org.sanmibuh.tedee.bridge.adapter.secondary.event;

import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.sanmibuh.framework.notifier.Notifier;
import org.sanmibuh.tedee.bridge.domain.event.BridgeConnected;

@RequiredArgsConstructor
public final class BridgeConnectedNotificationHandler
    implements DomainEventHandler<BridgeConnected> {

  private final Notifier notifier;
  private final LocalizedMessages messages;

  @Override
  public void handle(final BridgeConnected event) {
    notifier.notify(messages.get("bridge.connected"));
  }
}
