package org.sanmibuh.tedee.lock.adapter.secondary.event;

import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.sanmibuh.framework.notifier.Notifier;
import org.sanmibuh.tedee.lock.domain.event.LockDisconnected;

@RequiredArgsConstructor
public final class LockDisconnectedNotificationHandler
    implements DomainEventHandler<LockDisconnected> {

  private final Notifier notifier;
  private final LocalizedMessages messages;

  @Override
  public void handle(final LockDisconnected event) {
    notifier.notify(messages.get("lock.disconnected", event.name()));
  }
}
