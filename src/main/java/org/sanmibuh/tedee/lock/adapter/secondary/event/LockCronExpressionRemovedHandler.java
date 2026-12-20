package org.sanmibuh.tedee.lock.adapter.secondary.event;

import lombok.RequiredArgsConstructor;
import org.sanmibuh.ddd.port.DomainEventHandler;
import org.sanmibuh.tedee.lock.adapter.LockScheduler;
import org.sanmibuh.tedee.lock.domain.event.LockCronExpressionRemoved;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public final class LockCronExpressionRemovedHandler
    implements DomainEventHandler<LockCronExpressionRemoved> {

  private final LockScheduler lockScheduler;

  @Override
  public void handle(final LockCronExpressionRemoved event) {
    lockScheduler.cancel(event.aggregateId(), event.cronExpression());
  }
}
