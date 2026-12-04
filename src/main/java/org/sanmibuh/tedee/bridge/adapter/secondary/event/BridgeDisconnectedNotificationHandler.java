package org.sanmibuh.tedee.bridge.adapter.secondary.event;

import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.sanmibuh.framework.notifier.Notifier;
import org.sanmibuh.tedee.bridge.domain.event.BridgeDisconnected;

@RequiredArgsConstructor
public final class BridgeDisconnectedNotificationHandler
    implements DomainEventHandler<BridgeDisconnected> {

  private final Notifier notifier;
  private final LocalizedMessages messages;

  @Override
  public void handle(final BridgeDisconnected event) {
    notifier.notify(messages.get("bridge.disconnected"));
  }
}
