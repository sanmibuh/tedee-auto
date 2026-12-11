package org.sanmibuh.tedee.lock.adapter.secondary.event;

import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.sanmibuh.framework.i18n.LocalizedMessages;
import org.sanmibuh.framework.notifier.Notifier;
import org.sanmibuh.tedee.lock.domain.event.LockStatusReported;
import org.sanmibuh.tedee.lock.domain.vo.LockJamStatus;

@RequiredArgsConstructor
public final class LockStatusReportedNotificationHandler
    implements DomainEventHandler<LockStatusReported> {

  private final Notifier notifier;
  private final LocalizedMessages messages;

  @Override
  public void handle(final LockStatusReported event) {
    notifier.notify(
        messages.get("lock.state." + event.state().name().toLowerCase(Locale.ROOT), event.name()));

    if (event.jamStatus() == LockJamStatus.JAMMED) {
      notifier.notify(messages.get("lock.jammed", event.name()));
    }
  }
}
