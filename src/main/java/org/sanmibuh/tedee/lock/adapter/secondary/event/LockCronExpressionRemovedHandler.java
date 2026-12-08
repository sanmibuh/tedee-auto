package org.sanmibuh.tedee.lock.adapter.secondary.event;

import org.sanmibuh.ddd.port.DomainEventHandler;
import org.sanmibuh.tedee.lock.domain.event.LockCronExpressionRemoved;
import org.springframework.stereotype.Component;

@Component
public final class LockCronExpressionRemovedHandler
    implements DomainEventHandler<LockCronExpressionRemoved> {

  @Override
  public void handle(final LockCronExpressionRemoved event) {
    // No-op
  }
}
