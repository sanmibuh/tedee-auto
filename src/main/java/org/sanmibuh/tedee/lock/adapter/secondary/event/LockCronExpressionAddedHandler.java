package org.sanmibuh.tedee.lock.adapter.secondary.event;

import org.sanmibuh.ddd.port.DomainEventHandler;
import org.sanmibuh.tedee.lock.domain.event.LockCronExpressionAdded;
import org.springframework.stereotype.Component;

@Component
public final class LockCronExpressionAddedHandler
    implements DomainEventHandler<LockCronExpressionAdded> {

  @Override
  public void handle(final LockCronExpressionAdded event) {
    // No-op
  }
}
