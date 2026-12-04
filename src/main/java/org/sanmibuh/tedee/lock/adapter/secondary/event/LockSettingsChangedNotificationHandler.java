package org.sanmibuh.tedee.lock.adapter.secondary.event;

import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.sanmibuh.framework.notifier.Notifier;
import org.sanmibuh.tedee.lock.domain.event.LockSettingsChanged;

@RequiredArgsConstructor
public final class LockSettingsChangedNotificationHandler
    implements DomainEventHandler<LockSettingsChanged> {

  private final Notifier notifier;
  private final LocalizedMessages messages;

  @Override
  public void handle(final LockSettingsChanged event) {
    notifier.notify(messages.get("lock.settings_changed", event.name()));
  }
}
